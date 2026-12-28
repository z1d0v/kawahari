package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.KeyAction
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.RawKeyEvent
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class MySpinWireProtocolTest {

    @Test
    fun controlProtocolExecutesRealV3PbcAndPinHandshakeWithPhoneSpeakingFirst() {
        val sent = mutableListOf<JSONObject>()
        var joinedPeer: String? = null
        var joinedPin: String? = "UNSET"

        val proto = ControlProtocol(
            sendLine = { line -> sent += JSONObject(line) },
            host = object : ControlProtocol.Host {
                override fun p2pDeviceName(): String = "TestPhone"
                override fun wifiEnabled(): Boolean = true
                override fun joinWifi(peerName: String, pin: String?) {
                    joinedPeer = peerName
                    joinedPin = pin
                }
                override fun onControlEnded(reason: String) {}
                override fun log(msg: String) {}
            },
            regionCode = "DE",
        )

        // Step 1: Phone speaks first with phoneDetectRequest (string version "3")
        proto.start()
        assertEquals(1, sent.size)
        assertEquals("phoneDetectRequest", sent[0].getString("type"))
        assertEquals("3", sent[0].getString("version"))
        val detectId = sent[0].getString("id")

        // Dash replies iviDetectResponse
        proto.onLine("""{"id":"$detectId","type":"iviDetectResponse"}""")
        assertEquals("phoneInitRequest", sent[1].getString("type"))
        assertEquals(3, sent[1].getJSONObject("payload").getInt("version"))
        val initId = sent[1].getString("id")

        // Step 2: Dash replies iviInitResponse (P2P + PIN)
        proto.onLine(
            """{"id":"$initId","type":"iviInitResponse","payload":{"version":3,"customerID":"Kawasaki","connectionType":"P2P","authenticationType":"PIN"}}""",
        )
        assertEquals("phoneWlanStateNotification", sent[2].getString("type"))
        assertEquals("READY", sent[2].getJSONObject("payload").getString("phoneWlanState"))
        assertEquals("phoneWlanStateRequest", sent[3].getString("type"))
        val wlanStateId = sent[3].getString("id")

        // Step 3: Dash replies iviWlanStateResponse READY -> Phone sends PIN connection request
        proto.onLine("""{"id":"$wlanStateId","type":"iviWlanStateResponse","payload":{"iviWlanState":"READY"}}""")
        assertEquals("phoneWlanP2PPinConnectionRequest", sent[4].getString("type"))
        val connId = sent[4].getString("id")

        // Step 4: Dash replies with P2P peer deviceName + WPS PIN -> Host joins Wi-Fi Direct
        proto.onLine(
            """{"id":"$connId","type":"iviWlanP2PPinConnectionResponse","payload":{"deviceName":"DIRECT-KAWASAKI","frequencyBand":2,"pin":"12345678"}}""",
        )
        assertEquals("DIRECT-KAWASAKI", joinedPeer)
        assertEquals("12345678", joinedPin)
        assertEquals(ControlProtocol.Step.JOINING, proto.step)

        // Step 5: Phone joins P2P -> notifies dash phoneWlanState = CONNECTED
        proto.onWifiJoined()
        assertEquals(ControlProtocol.Step.CONNECTED, proto.step)
        assertEquals("phoneWlanStateNotification", sent[5].getString("type"))
        assertEquals("CONNECTED", sent[5].getJSONObject("payload").getString("phoneWlanState"))

        // Dash queries phone WLAN state mid-session -> echoes id with CONNECTED
        proto.onLine("""{"id":"dash-q-99","type":"iviWlanStateRequest","payload":{}}""")
        assertEquals("phoneWlanStateResponse", sent[6].getString("type"))
        assertEquals("dash-q-99", sent[6].getString("id"))
        assertEquals("CONNECTED", sent[6].getJSONObject("payload").getString("phoneWlanState"))
    }

    @Test
    fun udpAnnouncementParsesKawasakiJsonAndRejectsSpoofedSenders() {
        val raw = """{"hostname":"192.168.49.1","port":7195,"version":2,"identification":{"manufacturer":"Kawasaki","model":"ICC_6_5","vendor":"Bosch","version":"2.0.9"}}"""
        val ann = DashAnnouncement.parse(raw)
        assertNotNull(ann)
        assertEquals("192.168.49.1", ann!!.host)
        assertEquals(7195, ann.port)
        assertEquals("Kawasaki", ann.manufacturer)
        assertEquals("ICC_6_5", ann.model)

        val expectedOwner = InetAddress.getByName("192.168.49.1")
        val wrongSender = InetAddress.getByName("192.168.49.99")
        assertTrue(DashAnnouncement.accepts(ann, expectedOwner, expectedOwner))
        assertFalse(DashAnnouncement.accepts(ann, wrongSender, expectedOwner))

        val dnsSpoof = DashAnnouncement.parse(raw.replace("192.168.49.1", "evil.example.com"))
        assertFalse(DashAnnouncement.accepts(dnsSpoof, expectedOwner, expectedOwner))
    }

    @Test
    fun extractPartNumberSafeDecodesRealKawasakiBinaryReversedHexWithoutVin() {
        // Real H2 SX SE part number "25036-0039": bytes 0..7 reversed hex -> "0000000250360039"
        val identityPayload = ByteArray(25)
        // Reversed bytes of 00 00 00 02 50 36 00 39 -> [39, 00, 36, 50, 02, 00, 00, 00]
        val partBytes = byteArrayOf(0x39, 0x00, 0x36, 0x50, 0x02, 0x00, 0x00, 0x00)
        System.arraycopy(partBytes, 0, identityPayload, 0, 8)
        // Append fake 17-char VIN bytes 8..24 to ensure VIN is never returned
        val fakeVin = "432100AR920TXZBKJ".toByteArray()
        System.arraycopy(fakeVin, 0, identityPayload, 8, 17)

        val parsed = DashProtocol.extractPartNumberSafe(identityPayload)
        assertEquals("25036-0039", parsed)
    }

    @Test
    fun endToEndTcp209HandshakeFramesKeysAndReadOnlyOemOverLoopbackSocket() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val frameReceivedLatch = CountDownLatch(1)
        val receivedFrameHeader = ByteArray(DashProtocol.FRAMEBUFFER_HEADER_SIZE)
        var receivedJpegTail = ByteArray(0)
        val receivedOemCodes = mutableListOf<Int>()

        val dashThread = thread(isDaemon = true) {
            server.use { srv ->
                srv.accept().use { conn ->
                    val input = DataInputStream(BufferedInputStream(conn.getInputStream()))
                    val out = conn.getOutputStream()

                    // 1. Expect Ping(0)
                    val p0 = DashProtocol.readPacket(input)
                    assertEquals(DashProtocol.MSG_PING, p0.type)
                    assertEquals(4, p0.payload.size)

                    // 2. Send ClientProtocolVersion 2.0.9
                    val verPayload = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
                        .putShort(2).putShort(0).putShort(9).array()
                    DashProtocol.writePacket(out, DashProtocol.MSG_CLIENT_PROTOCOL_VERSION, verPayload)

                    // 3. Expect ServerProtocolAck(1)
                    val pAck = DashProtocol.readPacket(input)
                    assertEquals(DashProtocol.MSG_SERVER_PROTOCOL_ACK, pAck.type)
                    assertEquals(1, pAck.payload[0].toInt())

                    // 4. Send ClientInit (ICC_6_5, 864x320, ARGB8888, JPEG, keys [12,14,30,31])
                    val nameBytes = "ICC_6_5".toByteArray()
                    val initBuf = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN).apply {
                        put(1); putShort(nameBytes.size.toShort()); put(nameBytes)
                        putShort(864); putShort(320); putShort(142); putShort(52)
                        putInt(0x335)
                        put(3); put(2); putInt(0); put(0)
                        putInt(1)
                        put(0) // customData count
                        put(4); put(12); put(14); put(30); put(31)
                        putShort(0); putInt(0)
                    }
                    val initPayload = initBuf.array().copyOf(initBuf.position())
                    DashProtocol.writePacket(out, DashProtocol.MSG_CLIENT_INIT, initPayload)

                    // 5. Expect ServerInitAck, ServerInit, ServerInitDone
                    var gotInitDone = false
                    while (!gotInitDone) {
                        val pkt = DashProtocol.readPacket(input)
                        if (pkt.type == DashProtocol.MSG_SERVER_INIT_DONE) {
                            assertEquals(1, pkt.payload[0].toInt())
                            gotInitDone = true
                        }
                    }

                    // 6. Send ClientInitDone(1) + FramebufferUpdateRequest + Handlebar Key + OEM Ready
                    DashProtocol.writePacket(out, DashProtocol.MSG_CLIENT_INIT_DONE, byteArrayOf(1))
                    DashProtocol.writePacket(out, DashProtocol.MSG_FRAMEBUFFER_UPDATE_REQUEST, ByteArray(13))
                    val keyPayload = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
                        .put(5).putShort(1).putShort(1).put(30).array() // kind=5, PRESS(1), len=1, UP(30)
                    DashProtocol.writePacket(out, DashProtocol.MSG_CLIENT_CUSTOM_DATA, keyPayload)
                    DashProtocol.writePacket(out, DashProtocol.MSG_REQUEST, DashProtocol.encodeRequest(6))

                    // 7. Read incoming packets until FramebufferUpdate + at least 1 read-only OEMData arrive
                    val deadline = System.currentTimeMillis() + 5_000L
                    while (System.currentTimeMillis() < deadline &&
                        (frameReceivedLatch.count > 0 || receivedOemCodes.isEmpty())
                    ) {
                        val pkt = DashProtocol.readPacket(input)
                        when (pkt.type) {
                            DashProtocol.MSG_FRAMEBUFFER_UPDATE -> {
                                System.arraycopy(pkt.payload, 0, receivedFrameHeader, 0, DashProtocol.FRAMEBUFFER_HEADER_SIZE)
                                receivedJpegTail = pkt.payload.copyOfRange(DashProtocol.FRAMEBUFFER_HEADER_SIZE, pkt.payload.size)
                                frameReceivedLatch.countDown()
                            }
                            DashProtocol.MSG_OEM_DATA -> {
                                val cmd = ByteBuffer.wrap(pkt.payload, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
                                receivedOemCodes += cmd
                            }
                        }
                    }
                }
            }
        }

        val client = DashTcpClient()
        try {
            // Subscribe to hot SharedFlow BEFORE attaching socket so immediate key events aren't missed
            val firstKeyDeferred = async {
                withTimeout(4_000L) { client.keyEvents.first() }
            }
            val sock = Socket(InetAddress.getLoopbackAddress(), server.localPort)
            client.attachSocket(sock, peerLabel = "Test H2 SX", enableReadOnlyOem = true)

            // Wait for CONNECTED
            withTimeout(4_000L) {
                client.linkStatus.first { it == LinkStatus.CONNECTED }
            }
            assertEquals("ICC_6_5", client.bikeInfo.value.dashModel)
            assertEquals("2.0.9", client.bikeInfo.value.mySpinProtocolVersion)

            // Wait for handlebar key event UP(30) PRESS
            val key = firstKeyDeferred.await()
            assertEquals(30, key.keyCode)
            assertEquals(KeyAction.PRESS, key.action)

            // Send fake JPEG frame and verify 25-byte FramebufferUpdate header + JPEG bytes
            val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x12, 0x34, 0xFF.toByte(), 0xD9.toByte())
            client.sendFrame(fakeJpeg, fakeJpeg.size)
            assertTrue("Dash should receive FramebufferUpdate", frameReceivedLatch.await(3, TimeUnit.SECONDS))

            val hdr = ByteBuffer.wrap(receivedFrameHeader).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(0, hdr.int)                 // screenId
            assertEquals(1, hdr.get().toInt())       // rect count
            assertEquals(0, hdr.short.toInt())       // x
            assertEquals(0, hdr.short.toInt())       // y
            assertEquals(864, hdr.short.toInt())     // width
            assertEquals(320, hdr.short.toInt())     // height
            assertEquals(3, hdr.get().toInt())       // pixelFormat
            assertEquals(2, hdr.get().toInt())       // endianness
            assertEquals(1, hdr.int)                 // compression JPEG
            assertEquals(0, hdr.get().toInt())       // frameExtra
            assertEquals(100, hdr.get().toInt())     // scaleX
            assertEquals(100, hdr.get().toInt())     // scaleY
            assertEquals(fakeJpeg.size, hdr.int)     // jpegLength
            assertEquals(fakeJpeg.size, receivedJpegTail.size)

            // Verify read-only OEM commands were sent and ZERO forbidden write opcodes appeared
            val forbidden = setOf(0x00060000, 0x000D0000, 0x01000000)
            assertTrue(receivedOemCodes.none { it in forbidden })
        } finally {
            client.disconnect()
            dashThread.join(2_000L)
        }
    }

    @Test
    fun sequentialOemInfoReplyPopulatesRealFuelBarsAndRange() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val dashThread = thread(isDaemon = true) {
            server.use { srv ->
                srv.accept().use { conn ->
                    val input = DataInputStream(BufferedInputStream(conn.getInputStream()))
                    val out = conn.getOutputStream()

                    // Handshake
                    DashProtocol.readPacket(input) // Ping(0)
                    val verPayload = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
                        .putShort(2).putShort(0).putShort(9).array()
                    DashProtocol.writePacket(out, DashProtocol.MSG_CLIENT_PROTOCOL_VERSION, verPayload)
                    DashProtocol.readPacket(input) // ServerProtocolAck

                    val nameBytes = "ICC_6_5".toByteArray()
                    val initBuf = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN).apply {
                        put(1); putShort(nameBytes.size.toShort()); put(nameBytes)
                        putShort(864); putShort(320); putShort(142); putShort(52)
                        putInt(0x335); put(3); put(2); putInt(0); put(0); putInt(1); put(0)
                        put(4); put(12); put(14); put(30); put(31); putShort(0); putInt(0)
                    }
                    DashProtocol.writePacket(out, DashProtocol.MSG_CLIENT_INIT, initBuf.array().copyOf(initBuf.position()))
                    while (DashProtocol.readPacket(input).type != DashProtocol.MSG_SERVER_INIT_DONE) {}
                    DashProtocol.writePacket(out, DashProtocol.MSG_CLIENT_INIT_DONE, byteArrayOf(1))
                    DashProtocol.writePacket(out, DashProtocol.MSG_REQUEST, DashProtocol.encodeRequest(DashProtocol.REQUEST_START_OEM_DATA))

                    // Respond to sequential OEM commands: echo START_LIVE_DATA, then return real INFO (5/6 bars, 210 km)
                    val deadline = System.currentTimeMillis() + 5_000L
                    var infoSent = false
                    while (System.currentTimeMillis() < deadline && !infoSent) {
                        val pkt = DashProtocol.readPacket(input)
                        if (pkt.type == DashProtocol.MSG_OEM_DATA && pkt.payload.size >= 18) {
                            val cmd = ByteBuffer.wrap(pkt.payload, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
                            when (cmd) {
                                ReadOnlyOemCommand.START_LIVE_DATA.code -> {
                                    // Echo START_LIVE_DATA so scheduler advances immediately to READ_INFO
                                    val inner = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                                        .putInt(cmd).putInt(0).putInt(0).array()
                                    val env = ByteBuffer.allocate(6 + inner.size).order(ByteOrder.LITTLE_ENDIAN)
                                        .putInt(cmd).putShort(inner.size.toShort()).put(inner).array()
                                    DashProtocol.writePacket(out, DashProtocol.MSG_OEM_DATA, env)
                                }
                                ReadOnlyOemCommand.READ_INFO.code -> {
                                    val infoFields = IntArray(12).apply {
                                        this[0] = 18_420 // odometer km
                                        this[3] = 63     // 6.3 L/100 km avg
                                        this[7] = 210    // dash range 210 km
                                        this[9] = 5      // 5 of 6 fuel bars!
                                    }
                                    val inner = ByteBuffer.allocate(12 + 48).order(ByteOrder.LITTLE_ENDIAN).apply {
                                        putInt(IncomingOemReply.INFO)
                                        putInt(0)
                                        putInt(48)
                                        infoFields.forEach { putInt(it) }
                                    }.array()
                                    val env = ByteBuffer.allocate(6 + inner.size).order(ByteOrder.LITTLE_ENDIAN)
                                        .putInt(IncomingOemReply.INFO).putShort(inner.size.toShort()).put(inner).array()
                                    DashProtocol.writePacket(out, DashProtocol.MSG_OEM_DATA, env)
                                    infoSent = true
                                }
                            }
                        }
                    }
                    Thread.sleep(200)
                }
            }
        }

        val client = DashTcpClient()
        try {
            val fuelTelemetryDeferred = async {
                withTimeout(4_000L) { client.telemetry.first { it.hasFuelReading } }
            }
            val sock = Socket(InetAddress.getLoopbackAddress(), server.localPort)
            client.attachSocket(sock, peerLabel = "Test H2 SX", enableReadOnlyOem = true)

            val telem = fuelTelemetryDeferred.await()
            assertTrue(telem.hasFuelReading)
            assertEquals(5, telem.fuelBars)
            assertEquals(210, telem.dashRangeKm)
            assertEquals(210, telem.estimatedRangeKm)
            assertEquals(18_420, telem.odometerKm)
            assertEquals(6.3f, telem.avgConsumptionLPer100Km!!, 0.01f)
            assertFalse(telem.isLowFuel)

            assertEquals(5, client.bikeInfo.value.fuelBars)
            assertEquals(210, client.bikeInfo.value.estimatedRangeKm)
        } finally {
            client.disconnect()
            dashThread.join(2_000L)
        }
    }

    @Test
    fun parseRidingSetupDecodesH2SxSeModePowertrainAndKecsSuspension() {
        val fields = IntArray(16).apply {
            this[0] = 3  // KTRC = 2
            this[1] = 1  // Power = Full
            this[2] = 2  // KQS = On
            this[3] = 3  // KEBC = Light
            this[4] = 8  // Load adjust = +2 (8 - 6)
            this[5] = 2  // Rear preload = Rider + Luggage
            this[6] = 4  // Riding mode = Rider
            this[7] = 1  // KECS = Hard
            this[8] = 7  // Front comp = +1
            this[9] = 6  // Front reb = 0
            this[10] = 5 // Rear comp = -1
            this[11] = 6 // Rear reb = 0
            this[12] = 1 // Solo
        }
        val payload = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN).apply {
            fields.forEach { putInt(it) }
        }.array()

        val setup = DashProtocol.parseRidingSetup(payload)
        assertNotNull(setup)
        assertEquals("Rider", setup!!.ridingMode)
        assertEquals("Full", setup.powerMode)
        assertEquals("2", setup.ktrcLevel)
        assertEquals("On", setup.kqsEnabled)
        assertEquals("Light", setup.kebcMode)
        assertEquals("Hard", setup.kecsMode)
        assertEquals("Rider + Luggage", setup.kecsPreload)
        assertEquals("+2", setup.kecsLoadAdjust)
        assertEquals("+1", setup.frontCompression)
        assertEquals("0", setup.frontRebound)
        assertEquals("-1", setup.rearCompression)
        assertEquals("0", setup.rearRebound)
        assertEquals("Solo", setup.riderLoadMode)
        assertTrue(setup.hasKecsData)

        assertEquals("8,000 rpm", DashProtocol.formatShiftLampRpm(21))
        assertEquals("Off", DashProtocol.formatShiftLampRpm(0))
        val gs = intArrayOf(1, 2, 27, 12, 2026, 14, 26, 0, 1, 0, 0, 21)
        assertEquals("2026-12-27 14:26", DashProtocol.formatDashClock(gs))
    }

    @Test
    fun inputMapperFiresOnceOnReleaseOrClickAndDebouncesDoubleEvents() {
        val mapper = InputMapper()
        // PRESS and LONG_PRESS are ignored
        assertEquals(null, mapper.map(RawKeyEvent(30, KeyAction.PRESS, 1_000_000_000L)))
        assertEquals(null, mapper.map(RawKeyEvent(30, KeyAction.LONG_PRESS, 1_050_000_000L)))

        // RELEASE fires UP once; an immediate CLICK 5 ms later for the same tap is debounced
        assertEquals(DashAction.UP, mapper.map(RawKeyEvent(30, KeyAction.RELEASE, 1_100_000_000L)))
        assertEquals(null, mapper.map(RawKeyEvent(30, KeyAction.CLICK, 1_105_000_000L)))

        // After debounce window, next tap fires cleanly; all 4 H2 SX codes map accurately
        assertEquals(DashAction.DOWN, mapper.map(RawKeyEvent(31, KeyAction.RELEASE, 1_110_000_000L)))
        assertEquals(DashAction.OK, mapper.map(RawKeyEvent(12, KeyAction.RELEASE, 1_120_000_000L)))
        assertEquals(DashAction.BACK, mapper.map(RawKeyEvent(14, KeyAction.RELEASE, 1_130_000_000L)))
        assertEquals(DashAction.UP, mapper.map(RawKeyEvent(30, KeyAction.RELEASE, 1_300_000_000L)))
    }
}
