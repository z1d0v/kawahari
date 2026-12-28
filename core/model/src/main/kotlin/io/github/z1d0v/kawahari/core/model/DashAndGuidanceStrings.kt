package io.github.z1d0v.kawahari.core.model

/**
 * Pure-JVM 8-language phrasebook for TFT instrument dash copy and spoken turn-by-turn voice guidance.
 * Supported locales: English, Spanish, French, Italian, Japanese, Portuguese (PT), Portuguese (BR), German.
 */
data class DashCopy(
    val readyTitle: String,
    val plannedCountdown: (Int) -> String,
    val resumePrefix: String,
    val resumeLabel: String,
    val noPlan: String,
    val fromHere: String,
    val noRoute: String,
    val quickLoopTitle: String,
    val adjustHint: String,
    val selectRow: String,
    val motorways: String,
    val none: String,
    val computeOffline: String,
    val returnLabel: String,
    val quickMenuTitle: String,
    val handlebarSubtitle: String,
    val favoritesTitle: String,
    val noFavoritesOnPhone: String,
    val returnToMap: String,
    val saveInPlanTab: String,
    val selectDestination: String,
    val noneSaved: String,
    val homeLabel: String,
    val homeAndMore: (Int) -> String,
    val countSaved: (Int) -> String,
    val fuelStopsTitle: String,
    val noFuelIndexed: String,
    val onRoute: String,
    val alongRoute: String,
    val stationsAhead: String,
    val rangePrefix: (String) -> String,
    val rangeApprox: (String) -> String,
    val arrivedTitle: String,
    val rideComplete: String,
    val storeLog: String,
    val dropPin: String,
    val recalculating: String,
    val lowFuel: String,
    val lowFuelRange: (String) -> String,
    val zoomLabel: String,
    val autoZoomLabel: String,
    val thenPrefix: String,
    val hairpinWord: String,
    val sharpWord: String,
    val leftInitial: String,
    val rightInitial: String,
    val footerHint: String,
    val themeSolar: String,
    val themeDay: String,
    val themeNight: String,
    val themeSun: String,
    val voiceMuted: String,
    val voiceActive: String,
    val avoidRoadAhead: String,
    val viaLeft: (Int) -> String,
    val stopGuidance: String,
    val curvyFromHere: String,
    val quickActionLabel: (QuickActionItem, DisplayUnits) -> String,
    val readyItemLabel: (ReadyMenuItem) -> String,
    val quickLoopRowLabel: (QuickLoopRow) -> String,
    val arrivalItemLabel: (ArrivalMenuItem) -> String,
    val profileLabel: (RouteProfile) -> String,
)

object DashStrings {

    fun forLanguage(language: AppLanguage): DashCopy = when (language.resolve()) {
        AppLanguage.ES -> ES
        AppLanguage.FR -> FR
        AppLanguage.IT -> IT
        AppLanguage.JA -> JA
        AppLanguage.PT_PT -> PT_PT
        AppLanguage.PT_BR -> PT_BR
        AppLanguage.DE -> DE
        else -> EN
    }

    private val EN = DashCopy(
        readyTitle = "Ready to ride",
        plannedCountdown = { "Planned on phone, starts in $it s" },
        resumePrefix = "Resume: ",
        resumeLabel = "Resume",
        noPlan = "No plan",
        fromHere = "From here",
        noRoute = "No route",
        quickLoopTitle = "Quick loop",
        adjustHint = "▲/▼ adjust · SELECT done",
        selectRow = "Select row",
        motorways = "Motorways",
        none = "None",
        computeOffline = "Compute offline",
        returnLabel = "Return",
        quickMenuTitle = "Quick menu",
        handlebarSubtitle = "Handlebar",
        favoritesTitle = "Favorites",
        noFavoritesOnPhone = "No favorites saved on phone",
        returnToMap = "Return to map",
        saveInPlanTab = "Save in Plan tab",
        selectDestination = "Select destination",
        noneSaved = "None saved",
        homeLabel = "Home",
        homeAndMore = { "Home & $it more" },
        countSaved = { "$it saved" },
        fuelStopsTitle = "Fuel stops",
        noFuelIndexed = "No fuel stations indexed ahead",
        onRoute = "on route",
        alongRoute = "Along route",
        stationsAhead = "Stations ahead",
        rangePrefix = { "Range ~$it" },
        rangeApprox = { "~$it range" },
        arrivedTitle = "Arrived",
        rideComplete = "Ride complete",
        storeLog = "Store log",
        dropPin = "Drop pin",
        recalculating = "RECALCULATING…",
        lowFuel = "LOW FUEL",
        lowFuelRange = { "LOW FUEL ~$it" },
        zoomLabel = "ZOOM",
        autoZoomLabel = "AUTO ZOOM",
        thenPrefix = "↳ then ",
        hairpinWord = "HAIRPIN",
        sharpWord = "SHARP",
        leftInitial = "L",
        rightInitial = "R",
        footerHint = "▲ / ▼ rotate   •   SELECT confirm   •   ↩ back",
        themeSolar = "Solar",
        themeDay = "Day",
        themeNight = "Night",
        themeSun = "Sun",
        voiceMuted = "Muted",
        voiceActive = "Active",
        avoidRoadAhead = "Avoid road ahead",
        viaLeft = { "$it via left" },
        stopGuidance = "Stop guidance",
        curvyFromHere = "Curvy from here",
        quickActionLabel = { item, u ->
            when (item) {
                QuickActionItem.FAVORITES -> "Favorites"
                QuickActionItem.NEXT_FUEL -> "Next fuel"
                QuickActionItem.DETOUR_2KM -> if (u.isImperialDistance) "Detour +1 mi" else "Detour +2 km"
                QuickActionItem.QUICK_LOOP -> "Quick loop"
                QuickActionItem.SKIP_WAYPOINT -> "Skip waypoint"
                QuickActionItem.CYCLE_THEME -> "Map theme"
                QuickActionItem.TOGGLE_VOICE -> "Voice guidance"
                QuickActionItem.END_ROUTE -> "End route"
                QuickActionItem.BACK_TO_MAP -> "Back to map"
            }
        },
        readyItemLabel = {
            when (it) {
                ReadyMenuItem.RESUME -> "Resume"
                ReadyMenuItem.FAVORITES -> "Favorites"
                ReadyMenuItem.QUICK_LOOP -> "Quick loop"
                ReadyMenuItem.FREE_RIDE -> "Free ride"
            }
        },
        quickLoopRowLabel = {
            when (it) {
                QuickLoopRow.LENGTH -> "Length"
                QuickLoopRow.CURVINESS -> "Curviness"
                QuickLoopRow.HEADING -> "Heading"
                QuickLoopRow.AVOID -> "Avoid"
                QuickLoopRow.START -> "START"
                QuickLoopRow.BACK -> "Back to map"
            }
        },
        arrivalItemLabel = {
            when (it) {
                ArrivalMenuItem.SAVE_RIDE -> "Save ride"
                ArrivalMenuItem.PARK_HERE -> "Park here"
                ArrivalMenuItem.FAVORITES -> "Favorites"
                ArrivalMenuItem.BACK_TO_MAP -> "Back to map"
            }
        },
        profileLabel = { it.label },
    )

    private val ES = DashCopy(
        readyTitle = "Listo para rodar",
        plannedCountdown = { "Planificado en móvil, inicia en $it s" },
        resumePrefix = "Reanudar: ",
        resumeLabel = "Reanudar",
        noPlan = "Sin plan",
        fromHere = "Desde aquí",
        noRoute = "Sin ruta",
        quickLoopTitle = "Ruta circular",
        adjustHint = "▲/▼ ajustar · SELECT ok",
        selectRow = "Elegir opción",
        motorways = "Autopistas",
        none = "Ninguno",
        computeOffline = "Calcular offline",
        returnLabel = "Volver",
        quickMenuTitle = "Menú rápido",
        handlebarSubtitle = "Manillar",
        favoritesTitle = "Favoritos",
        noFavoritesOnPhone = "Sin favoritos guardados",
        returnToMap = "Volver al mapa",
        saveInPlanTab = "Guardar en Plan",
        selectDestination = "Elegir destino",
        noneSaved = "Ninguno",
        homeLabel = "Casa",
        homeAndMore = { "Casa y $it más" },
        countSaved = { "$it guardados" },
        fuelStopsTitle = "Gasolineras",
        noFuelIndexed = "Sin gasolineras indexadas delante",
        onRoute = "en ruta",
        alongRoute = "En ruta",
        stationsAhead = "Estaciones delante",
        rangePrefix = { "Autonomía ~$it" },
        rangeApprox = { "~$it aut." },
        arrivedTitle = "Llegaste",
        rideComplete = "Ruta completada",
        storeLog = "Guardar registro",
        dropPin = "Marcar moto",
        recalculating = "RECALCULANDO…",
        lowFuel = "RESERVA",
        lowFuelRange = { "RESERVA ~$it" },
        zoomLabel = "ZOOM",
        autoZoomLabel = "AUTO ZOOM",
        thenPrefix = "↳ luego ",
        hairpinWord = "HORQUILLA",
        sharpWord = "CURVA",
        leftInitial = "I",
        rightInitial = "D",
        footerHint = "▲ / ▼ mover   •   SELECT ok   •   ↩ volver",
        themeSolar = "Solar",
        themeDay = "Día",
        themeNight = "Noche",
        themeSun = "Sol",
        voiceMuted = "Silencio",
        voiceActive = "Activa",
        avoidRoadAhead = "Evitar tramo",
        viaLeft = { "$it puntos rest." },
        stopGuidance = "Detener guía",
        curvyFromHere = "Curvas desde aquí",
        quickActionLabel = { item, u ->
            when (item) {
                QuickActionItem.FAVORITES -> "Favoritos"
                QuickActionItem.NEXT_FUEL -> "Gasolinera"
                QuickActionItem.DETOUR_2KM -> if (u.isImperialDistance) "Desvío +1 mi" else "Desvío +2 km"
                QuickActionItem.QUICK_LOOP -> "Ruta circular"
                QuickActionItem.SKIP_WAYPOINT -> "Saltar punto"
                QuickActionItem.CYCLE_THEME -> "Tema mapa"
                QuickActionItem.TOGGLE_VOICE -> "Guía de voz"
                QuickActionItem.END_ROUTE -> "Finalizar ruta"
                QuickActionItem.BACK_TO_MAP -> "Volver al mapa"
            }
        },
        readyItemLabel = {
            when (it) {
                ReadyMenuItem.RESUME -> "Reanudar"
                ReadyMenuItem.FAVORITES -> "Favoritos"
                ReadyMenuItem.QUICK_LOOP -> "Ruta circular"
                ReadyMenuItem.FREE_RIDE -> "Mapa libre"
            }
        },
        quickLoopRowLabel = {
            when (it) {
                QuickLoopRow.LENGTH -> "Distancia"
                QuickLoopRow.CURVINESS -> "Curvas"
                QuickLoopRow.HEADING -> "Rumbo"
                QuickLoopRow.AVOID -> "Evitar"
                QuickLoopRow.START -> "INICIAR"
                QuickLoopRow.BACK -> "Volver al mapa"
            }
        },
        arrivalItemLabel = {
            when (it) {
                ArrivalMenuItem.SAVE_RIDE -> "Guardar ruta"
                ArrivalMenuItem.PARK_HERE -> "Aparcar aquí"
                ArrivalMenuItem.FAVORITES -> "Favoritos"
                ArrivalMenuItem.BACK_TO_MAP -> "Volver al mapa"
            }
        },
        profileLabel = {
            when (it) {
                RouteProfile.FASTEST -> "Rápida"
                RouteProfile.CURVY -> "Curvas"
                RouteProfile.EXTRA_CURVY -> "Extra curvas"
                RouteProfile.WALK_DIRECT -> "A pie"
                RouteProfile.WALK_SCENIC -> "A pie escénica"
            }
        },
    )

    private val FR = DashCopy(
        readyTitle = "Prêt à rouler",
        plannedCountdown = { "Prévu sur téléphone, départ dans $it s" },
        resumePrefix = "Reprendre : ",
        resumeLabel = "Reprendre",
        noPlan = "Aucun trajet",
        fromHere = "D'ici",
        noRoute = "Sans itinéraire",
        quickLoopTitle = "Boucle rapide",
        adjustHint = "▲/▼ régler · SELECT valider",
        selectRow = "Choisir",
        motorways = "Autoroutes",
        none = "Aucun",
        computeOffline = "Calcul hors ligne",
        returnLabel = "Retour",
        quickMenuTitle = "Menu rapide",
        handlebarSubtitle = "Guidon",
        favoritesTitle = "Favoris",
        noFavoritesOnPhone = "Aucun favori enregistré",
        returnToMap = "Retour carte",
        saveInPlanTab = "Ajouter dans Plan",
        selectDestination = "Choisir destination",
        noneSaved = "Aucun",
        homeLabel = "Domicile",
        homeAndMore = { "Domicile + $it" },
        countSaved = { "$it enregistrés" },
        fuelStopsTitle = "Carburant",
        noFuelIndexed = "Aucune station indexée devant",
        onRoute = "sur route",
        alongRoute = "Sur l'itinéraire",
        stationsAhead = "Stations devant",
        rangePrefix = { "Autonomie ~$it" },
        rangeApprox = { "~$it aut." },
        arrivedTitle = "Arrivé",
        rideComplete = "Trajet terminé",
        storeLog = "Sauvegarder",
        dropPin = "Marquer moto",
        recalculating = "RECALCUL…",
        lowFuel = "RÉSERVE",
        lowFuelRange = { "RÉSERVE ~$it" },
        zoomLabel = "ZOOM",
        autoZoomLabel = "ZOOM AUTO",
        thenPrefix = "↳ puis ",
        hairpinWord = "ÉPINGLE",
        sharpWord = "VIRAGE",
        leftInitial = "G",
        rightInitial = "D",
        footerHint = "▲ / ▼ défiler   •   SELECT valider   •   ↩ retour",
        themeSolar = "Solaire",
        themeDay = "Jour",
        themeNight = "Nuit",
        themeSun = "Soleil",
        voiceMuted = "Muet",
        voiceActive = "Active",
        avoidRoadAhead = "Éviter devant",
        viaLeft = { "$it étapes rest." },
        stopGuidance = "Arrêter guidage",
        curvyFromHere = "Sinueux d'ici",
        quickActionLabel = { item, u ->
            when (item) {
                QuickActionItem.FAVORITES -> "Favoris"
                QuickActionItem.NEXT_FUEL -> "Carburant"
                QuickActionItem.DETOUR_2KM -> if (u.isImperialDistance) "Détour +1 mi" else "Détour +2 km"
                QuickActionItem.QUICK_LOOP -> "Boucle rapide"
                QuickActionItem.SKIP_WAYPOINT -> "Passer étape"
                QuickActionItem.CYCLE_THEME -> "Thème carte"
                QuickActionItem.TOGGLE_VOICE -> "Guidage vocal"
                QuickActionItem.END_ROUTE -> "Fin trajet"
                QuickActionItem.BACK_TO_MAP -> "Retour carte"
            }
        },
        readyItemLabel = {
            when (it) {
                ReadyMenuItem.RESUME -> "Reprendre"
                ReadyMenuItem.FAVORITES -> "Favoris"
                ReadyMenuItem.QUICK_LOOP -> "Boucle rapide"
                ReadyMenuItem.FREE_RIDE -> "Rouler libre"
            }
        },
        quickLoopRowLabel = {
            when (it) {
                QuickLoopRow.LENGTH -> "Distance"
                QuickLoopRow.CURVINESS -> "Virages"
                QuickLoopRow.HEADING -> "Cap"
                QuickLoopRow.AVOID -> "Éviter"
                QuickLoopRow.START -> "DÉMARRER"
                QuickLoopRow.BACK -> "Retour carte"
            }
        },
        arrivalItemLabel = {
            when (it) {
                ArrivalMenuItem.SAVE_RIDE -> "Enregistrer"
                ArrivalMenuItem.PARK_HERE -> "Garer ici"
                ArrivalMenuItem.FAVORITES -> "Favoris"
                ArrivalMenuItem.BACK_TO_MAP -> "Retour carte"
            }
        },
        profileLabel = {
            when (it) {
                RouteProfile.FASTEST -> "Rapide"
                RouteProfile.CURVY -> "Sinueux"
                RouteProfile.EXTRA_CURVY -> "Très sinueux"
                RouteProfile.WALK_DIRECT -> "À pied"
                RouteProfile.WALK_SCENIC -> "Balade"
            }
        },
    )

    private val IT = DashCopy(
        readyTitle = "Pronto a partire",
        plannedCountdown = { "Pianificato su telefono, avvio in $it s" },
        resumePrefix = "Riprendi: ",
        resumeLabel = "Riprendi",
        noPlan = "Nessun piano",
        fromHere = "Da qui",
        noRoute = "Senza percorso",
        quickLoopTitle = "Giro ad anello",
        adjustHint = "▲/▼ regola · SELECT ok",
        selectRow = "Seleziona",
        motorways = "Autostrade",
        none = "Nessuno",
        computeOffline = "Calcola offline",
        returnLabel = "Indietro",
        quickMenuTitle = "Menu rapido",
        handlebarSubtitle = "Manubrio",
        favoritesTitle = "Preferiti",
        noFavoritesOnPhone = "Nessun preferito salvato",
        returnToMap = "Torna alla mappa",
        saveInPlanTab = "Salva in Piano",
        selectDestination = "Scegli meta",
        noneSaved = "Nessuno",
        homeLabel = "Casa",
        homeAndMore = { "Casa e altri $it" },
        countSaved = { "$it salvati" },
        fuelStopsTitle = "Rifornimenti",
        noFuelIndexed = "Nessun distributore indicizzato",
        onRoute = "su rotta",
        alongRoute = "Sul percorso",
        stationsAhead = "Stazioni avanti",
        rangePrefix = { "Autonomia ~$it" },
        rangeApprox = { "~$it aut." },
        arrivedTitle = "Arrivato",
        rideComplete = "Giro completato",
        storeLog = "Salva log",
        dropPin = "Segna moto",
        recalculating = "RICALCOLO…",
        lowFuel = "RISERVA",
        lowFuelRange = { "RISERVA ~$it" },
        zoomLabel = "ZOOM",
        autoZoomLabel = "AUTO ZOOM",
        thenPrefix = "↳ poi ",
        hairpinWord = "TORNANTE",
        sharpWord = "CURVA",
        leftInitial = "S",
        rightInitial = "D",
        footerHint = "▲ / ▼ scorri   •   SELECT conferma   •   ↩ indietro",
        themeSolar = "Solare",
        themeDay = "Giorno",
        themeNight = "Notte",
        themeSun = "Sole",
        voiceMuted = "Muto",
        voiceActive = "Attiva",
        avoidRoadAhead = "Evita tratto",
        viaLeft = { "$it tappe rim." },
        stopGuidance = "Ferma guida",
        curvyFromHere = "Curve da qui",
        quickActionLabel = { item, u ->
            when (item) {
                QuickActionItem.FAVORITES -> "Preferiti"
                QuickActionItem.NEXT_FUEL -> "Benzina"
                QuickActionItem.DETOUR_2KM -> if (u.isImperialDistance) "Devia +1 mi" else "Devia +2 km"
                QuickActionItem.QUICK_LOOP -> "Giro anello"
                QuickActionItem.SKIP_WAYPOINT -> "Salta tappa"
                QuickActionItem.CYCLE_THEME -> "Tema mappa"
                QuickActionItem.TOGGLE_VOICE -> "Guida vocale"
                QuickActionItem.END_ROUTE -> "Fine rotta"
                QuickActionItem.BACK_TO_MAP -> "Torna a mappa"
            }
        },
        readyItemLabel = {
            when (it) {
                ReadyMenuItem.RESUME -> "Riprendi"
                ReadyMenuItem.FAVORITES -> "Preferiti"
                ReadyMenuItem.QUICK_LOOP -> "Giro anello"
                ReadyMenuItem.FREE_RIDE -> "Guida libera"
            }
        },
        quickLoopRowLabel = {
            when (it) {
                QuickLoopRow.LENGTH -> "Distanza"
                QuickLoopRow.CURVINESS -> "Curve"
                QuickLoopRow.HEADING -> "Direzione"
                QuickLoopRow.AVOID -> "Evita"
                QuickLoopRow.START -> "AVVIA"
                QuickLoopRow.BACK -> "Torna a mappa"
            }
        },
        arrivalItemLabel = {
            when (it) {
                ArrivalMenuItem.SAVE_RIDE -> "Salva giro"
                ArrivalMenuItem.PARK_HERE -> "Parcheggia qui"
                ArrivalMenuItem.FAVORITES -> "Preferiti"
                ArrivalMenuItem.BACK_TO_MAP -> "Torna a mappa"
            }
        },
        profileLabel = {
            when (it) {
                RouteProfile.FASTEST -> "Veloce"
                RouteProfile.CURVY -> "Curve"
                RouteProfile.EXTRA_CURVY -> "Extra curve"
                RouteProfile.WALK_DIRECT -> "A piedi"
                RouteProfile.WALK_SCENIC -> "Panoramica"
            }
        },
    )

    private val JA = DashCopy(
        readyTitle = "走行準備完了",
        plannedCountdown = { "スマホで設定済み・${it}秒後に開始" },
        resumePrefix = "再開: ",
        resumeLabel = "再開",
        noPlan = "ルートなし",
        fromHere = "現在地から",
        noRoute = "フリー走行",
        quickLoopTitle = "周回ルート",
        adjustHint = "▲/▼ 変更 · SELECT 確定",
        selectRow = "項目を選択",
        motorways = "高速道路",
        none = "なし",
        computeOffline = "オフライン計算",
        returnLabel = "戻る",
        quickMenuTitle = "クイックメニュー",
        handlebarSubtitle = "ハンドル操作",
        favoritesTitle = "お気に入り",
        noFavoritesOnPhone = "お気に入り未登録",
        returnToMap = "地図に戻る",
        saveInPlanTab = "スマホで登録",
        selectDestination = "目的地を選択",
        noneSaved = "未登録",
        homeLabel = "自宅",
        homeAndMore = { "自宅ほか${it}件" },
        countSaved = { "${it}件登録" },
        fuelStopsTitle = "給油スポット",
        noFuelIndexed = "前方に給油所データなし",
        onRoute = "ルート上",
        alongRoute = "ルート沿い",
        stationsAhead = "前方の給油所",
        rangePrefix = { "航続約$it" },
        rangeApprox = { "残約$it" },
        arrivedTitle = "目的地に到着",
        rideComplete = "走行完了",
        storeLog = "ログ保存",
        dropPin = "駐車位置保存",
        recalculating = "再検索中…",
        lowFuel = "燃料残少",
        lowFuelRange = { "残燃料 ~$it" },
        zoomLabel = "ズーム",
        autoZoomLabel = "自動ズーム",
        thenPrefix = "↳ 次 ",
        hairpinWord = "ヘアピン",
        sharpWord = "急カーブ",
        leftInitial = "左",
        rightInitial = "右",
        footerHint = "▲ / ▼ 選択   •   SELECT 決定   •   ↩ 戻る",
        themeSolar = "自動",
        themeDay = "昼",
        themeNight = "夜",
        themeSun = "晴天",
        voiceMuted = "ミュート",
        voiceActive = "オン",
        avoidRoadAhead = "前方を迂回",
        viaLeft = { "経由地 残$it" },
        stopGuidance = "案内を終了",
        curvyFromHere = "ワインディング",
        quickActionLabel = { item, u ->
            when (item) {
                QuickActionItem.FAVORITES -> "お気に入り"
                QuickActionItem.NEXT_FUEL -> "次の給油所"
                QuickActionItem.DETOUR_2KM -> if (u.isImperialDistance) "1マイル迂回" else "2km迂回"
                QuickActionItem.QUICK_LOOP -> "周回ルート"
                QuickActionItem.SKIP_WAYPOINT -> "経由地スキップ"
                QuickActionItem.CYCLE_THEME -> "地図テーマ"
                QuickActionItem.TOGGLE_VOICE -> "音声案内"
                QuickActionItem.END_ROUTE -> "案内終了"
                QuickActionItem.BACK_TO_MAP -> "地図に戻る"
            }
        },
        readyItemLabel = {
            when (it) {
                ReadyMenuItem.RESUME -> "ルート再開"
                ReadyMenuItem.FAVORITES -> "お気に入り"
                ReadyMenuItem.QUICK_LOOP -> "周回ルート"
                ReadyMenuItem.FREE_RIDE -> "フリー走行"
            }
        },
        quickLoopRowLabel = {
            when (it) {
                QuickLoopRow.LENGTH -> "距離"
                QuickLoopRow.CURVINESS -> "ルート種別"
                QuickLoopRow.HEADING -> "方角"
                QuickLoopRow.AVOID -> "回避"
                QuickLoopRow.START -> "開始"
                QuickLoopRow.BACK -> "地図に戻る"
            }
        },
        arrivalItemLabel = {
            when (it) {
                ArrivalMenuItem.SAVE_RIDE -> "走行ログ保存"
                ArrivalMenuItem.PARK_HERE -> "ここに駐車"
                ArrivalMenuItem.FAVORITES -> "お気に入り"
                ArrivalMenuItem.BACK_TO_MAP -> "地図に戻る"
            }
        },
        profileLabel = {
            when (it) {
                RouteProfile.FASTEST -> "最速"
                RouteProfile.CURVY -> "ワインディング"
                RouteProfile.EXTRA_CURVY -> "超ワインディング"
                RouteProfile.WALK_DIRECT -> "徒歩"
                RouteProfile.WALK_SCENIC -> "散策"
            }
        },
    )

    private val PT_PT = DashCopy(
        readyTitle = "Pronto a rolar",
        plannedCountdown = { "Planeado no telemóvel, inicia em $it s" },
        resumePrefix = "Retomar: ",
        resumeLabel = "Retomar",
        noPlan = "Sem plano",
        fromHere = "A partir daqui",
        noRoute = "Sem percurso",
        quickLoopTitle = "Volta rápida",
        adjustHint = "▲/▼ ajustar · SELECT ok",
        selectRow = "Escolher opção",
        motorways = "Autoestradas",
        none = "Nenhum",
        computeOffline = "Calcular offline",
        returnLabel = "Voltar",
        quickMenuTitle = "Menu rápido",
        handlebarSubtitle = "Guiador",
        favoritesTitle = "Favoritos",
        noFavoritesOnPhone = "Sem favoritos guardados",
        returnToMap = "Voltar ao mapa",
        saveInPlanTab = "Guardar em Planear",
        selectDestination = "Escolher destino",
        noneSaved = "Nenhum",
        homeLabel = "Casa",
        homeAndMore = { "Casa e mais $it" },
        countSaved = { "$it guardados" },
        fuelStopsTitle = "Combustível",
        noFuelIndexed = "Sem postos indexados à frente",
        onRoute = "em rota",
        alongRoute = "Ao longo da rota",
        stationsAhead = "Postos à frente",
        rangePrefix = { "Autonomia ~$it" },
        rangeApprox = { "~$it aut." },
        arrivedTitle = "Chegou",
        rideComplete = "Percurso concluído",
        storeLog = "Guardar registo",
        dropPin = "Marcar mota",
        recalculating = "A RECALCULAR…",
        lowFuel = "RESERVA",
        lowFuelRange = { "RESERVA ~$it" },
        zoomLabel = "ZOOM",
        autoZoomLabel = "ZOOM AUTO",
        thenPrefix = "↳ depois ",
        hairpinWord = "GANCHO",
        sharpWord = "CURVA",
        leftInitial = "E",
        rightInitial = "D",
        footerHint = "▲ / ▼ rodar   •   SELECT confirmar   •   ↩ voltar",
        themeSolar = "Solar",
        themeDay = "Dia",
        themeNight = "Noite",
        themeSun = "Sol",
        voiceMuted = "Sem som",
        voiceActive = "Ativa",
        avoidRoadAhead = "Evitar troço",
        viaLeft = { "$it pontos rest." },
        stopGuidance = "Parar navegação",
        curvyFromHere = "Curvas daqui",
        quickActionLabel = { item, u ->
            when (item) {
                QuickActionItem.FAVORITES -> "Favoritos"
                QuickActionItem.NEXT_FUEL -> "Combustível"
                QuickActionItem.DETOUR_2KM -> if (u.isImperialDistance) "Desvio +1 mi" else "Desvio +2 km"
                QuickActionItem.QUICK_LOOP -> "Volta rápida"
                QuickActionItem.SKIP_WAYPOINT -> "Saltar ponto"
                QuickActionItem.CYCLE_THEME -> "Tema do mapa"
                QuickActionItem.TOGGLE_VOICE -> "Guia por voz"
                QuickActionItem.END_ROUTE -> "Terminar rota"
                QuickActionItem.BACK_TO_MAP -> "Voltar ao mapa"
            }
        },
        readyItemLabel = {
            when (it) {
                ReadyMenuItem.RESUME -> "Retomar"
                ReadyMenuItem.FAVORITES -> "Favoritos"
                ReadyMenuItem.QUICK_LOOP -> "Volta rápida"
                ReadyMenuItem.FREE_RIDE -> "Mapa livre"
            }
        },
        quickLoopRowLabel = {
            when (it) {
                QuickLoopRow.LENGTH -> "Distância"
                QuickLoopRow.CURVINESS -> "Curvas"
                QuickLoopRow.HEADING -> "Rumo"
                QuickLoopRow.AVOID -> "Evitar"
                QuickLoopRow.START -> "INICIAR"
                QuickLoopRow.BACK -> "Voltar ao mapa"
            }
        },
        arrivalItemLabel = {
            when (it) {
                ArrivalMenuItem.SAVE_RIDE -> "Guardar viagem"
                ArrivalMenuItem.PARK_HERE -> "Estacionar aqui"
                ArrivalMenuItem.FAVORITES -> "Favoritos"
                ArrivalMenuItem.BACK_TO_MAP -> "Voltar ao mapa"
            }
        },
        profileLabel = {
            when (it) {
                RouteProfile.FASTEST -> "Mais rápida"
                RouteProfile.CURVY -> "Curvas"
                RouteProfile.EXTRA_CURVY -> "Extra curvas"
                RouteProfile.WALK_DIRECT -> "A pé"
                RouteProfile.WALK_SCENIC -> "A pé panor."
            }
        },
    )

    private val PT_BR = DashCopy(
        readyTitle = "Pronto para rodar",
        plannedCountdown = { "Planejado no celular, inicia em $it s" },
        resumePrefix = "Retomar: ",
        resumeLabel = "Retomar",
        noPlan = "Sem rota",
        fromHere = "A partir daqui",
        noRoute = "Sem destino",
        quickLoopTitle = "Volta rápida",
        adjustHint = "▲/▼ ajustar · SELECT ok",
        selectRow = "Escolher opção",
        motorways = "Rodovias",
        none = "Nenhum",
        computeOffline = "Calcular offline",
        returnLabel = "Voltar",
        quickMenuTitle = "Menu rápido",
        handlebarSubtitle = "Guidão",
        favoritesTitle = "Favoritos",
        noFavoritesOnPhone = "Nenhum favorito salvo",
        returnToMap = "Voltar ao mapa",
        saveInPlanTab = "Salvar em Planejar",
        selectDestination = "Escolher destino",
        noneSaved = "Nenhum",
        homeLabel = "Casa",
        homeAndMore = { "Casa e mais $it" },
        countSaved = { "$it salvos" },
        fuelStopsTitle = "Postos",
        noFuelIndexed = "Sem postos indexados à frente",
        onRoute = "na rota",
        alongRoute = "Na rota",
        stationsAhead = "Postos à frente",
        rangePrefix = { "Autonomia ~$it" },
        rangeApprox = { "~$it aut." },
        arrivedTitle = "Você chegou",
        rideComplete = "Passeio concluído",
        storeLog = "Salvar registro",
        dropPin = "Marcar moto",
        recalculating = "RECALCULANDO…",
        lowFuel = "RESERVA",
        lowFuelRange = { "RESERVA ~$it" },
        zoomLabel = "ZOOM",
        autoZoomLabel = "ZOOM AUTO",
        thenPrefix = "↳ depois ",
        hairpinWord = "COTOVELO",
        sharpWord = "CURVA",
        leftInitial = "E",
        rightInitial = "D",
        footerHint = "▲ / ▼ mover   •   SELECT confirmar   •   ↩ voltar",
        themeSolar = "Solar",
        themeDay = "Dia",
        themeNight = "Noite",
        themeSun = "Sol",
        voiceMuted = "Mudo",
        voiceActive = "Ativa",
        avoidRoadAhead = "Evitar trecho",
        viaLeft = { "$it paradas rest." },
        stopGuidance = "Parar navegação",
        curvyFromHere = "Curvas daqui",
        quickActionLabel = { item, u ->
            when (item) {
                QuickActionItem.FAVORITES -> "Favoritos"
                QuickActionItem.NEXT_FUEL -> "Próximo posto"
                QuickActionItem.DETOUR_2KM -> if (u.isImperialDistance) "Desvio +1 mi" else "Desvio +2 km"
                QuickActionItem.QUICK_LOOP -> "Volta rápida"
                QuickActionItem.SKIP_WAYPOINT -> "Pular parada"
                QuickActionItem.CYCLE_THEME -> "Tema do mapa"
                QuickActionItem.TOGGLE_VOICE -> "Voz de navegação"
                QuickActionItem.END_ROUTE -> "Encerrar rota"
                QuickActionItem.BACK_TO_MAP -> "Voltar ao mapa"
            }
        },
        readyItemLabel = {
            when (it) {
                ReadyMenuItem.RESUME -> "Retomar"
                ReadyMenuItem.FAVORITES -> "Favoritos"
                ReadyMenuItem.QUICK_LOOP -> "Volta rápida"
                ReadyMenuItem.FREE_RIDE -> "Mapa livre"
            }
        },
        quickLoopRowLabel = {
            when (it) {
                QuickLoopRow.LENGTH -> "Distância"
                QuickLoopRow.CURVINESS -> "Curvas"
                QuickLoopRow.HEADING -> "Direção"
                QuickLoopRow.AVOID -> "Evitar"
                QuickLoopRow.START -> "INICIAR"
                QuickLoopRow.BACK -> "Voltar ao mapa"
            }
        },
        arrivalItemLabel = {
            when (it) {
                ArrivalMenuItem.SAVE_RIDE -> "Salvar passeio"
                ArrivalMenuItem.PARK_HERE -> "Estacionar aqui"
                ArrivalMenuItem.FAVORITES -> "Favoritos"
                ArrivalMenuItem.BACK_TO_MAP -> "Voltar ao mapa"
            }
        },
        profileLabel = {
            when (it) {
                RouteProfile.FASTEST -> "Mais rápida"
                RouteProfile.CURVY -> "Curvas"
                RouteProfile.EXTRA_CURVY -> "Extra curvas"
                RouteProfile.WALK_DIRECT -> "A pé"
                RouteProfile.WALK_SCENIC -> "Caminhada"
            }
        },
    )

    private val DE = DashCopy(
        readyTitle = "Fahrbereit",
        plannedCountdown = { "Am Handy geplant, Start in $it s" },
        resumePrefix = "Weiter: ",
        resumeLabel = "Fortsetzen",
        noPlan = "Kein Plan",
        fromHere = "Ab hier",
        noRoute = "Ohne Route",
        quickLoopTitle = "Rundtour",
        adjustHint = "▲/▼ ändern · SELECT ok",
        selectRow = "Zeile wählen",
        motorways = "Autobahnen",
        none = "Keine",
        computeOffline = "Offline berechnen",
        returnLabel = "Zurück",
        quickMenuTitle = "Schnellmenü",
        handlebarSubtitle = "Lenker",
        favoritesTitle = "Favoriten",
        noFavoritesOnPhone = "Keine Favoriten gespeichert",
        returnToMap = "Zur Karte",
        saveInPlanTab = "Im Plan-Tab speichern",
        selectDestination = "Ziel wählen",
        noneSaved = "Keine",
        homeLabel = "Zuhause",
        homeAndMore = { "Zuhause + $it" },
        countSaved = { "$it gespeichert" },
        fuelStopsTitle = "Tankstellen",
        noFuelIndexed = "Keine Tankstelle voraus erfasst",
        onRoute = "auf Route",
        alongRoute = "Entlang Route",
        stationsAhead = "Stationen voraus",
        rangePrefix = { "Reichweite ~$it" },
        rangeApprox = { "~$it Reichw." },
        arrivedTitle = "Angekommen",
        rideComplete = "Fahrt beendet",
        storeLog = "Log speichern",
        dropPin = "Pin setzen",
        recalculating = "NEUBERECHNUNG…",
        lowFuel = "RESERVE",
        lowFuelRange = { "RESERVE ~$it" },
        zoomLabel = "ZOOM",
        autoZoomLabel = "AUTO ZOOM",
        thenPrefix = "↳ dann ",
        hairpinWord = "KEHRE",
        sharpWord = "KURVE",
        leftInitial = "L",
        rightInitial = "R",
        footerHint = "▲ / ▼ wählen   •   SELECT ok   •   ↩ zurück",
        themeSolar = "Solar",
        themeDay = "Tag",
        themeNight = "Nacht",
        themeSun = "Sonne",
        voiceMuted = "Stumm",
        voiceActive = "Aktiv",
        avoidRoadAhead = "Abschnitt meiden",
        viaLeft = { "$it Wegpkt. offen" },
        stopGuidance = "Navigation aus",
        curvyFromHere = "Kurven ab hier",
        quickActionLabel = { item, u ->
            when (item) {
                QuickActionItem.FAVORITES -> "Favoriten"
                QuickActionItem.NEXT_FUEL -> "Nächste Tanke"
                QuickActionItem.DETOUR_2KM -> if (u.isImperialDistance) "Umleitung +1 mi" else "Umleitung +2 km"
                QuickActionItem.QUICK_LOOP -> "Rundtour"
                QuickActionItem.SKIP_WAYPOINT -> "Wegpunkt ausl."
                QuickActionItem.CYCLE_THEME -> "Kartenthema"
                QuickActionItem.TOGGLE_VOICE -> "Sprachführung"
                QuickActionItem.END_ROUTE -> "Route beenden"
                QuickActionItem.BACK_TO_MAP -> "Zur Karte"
            }
        },
        readyItemLabel = {
            when (it) {
                ReadyMenuItem.RESUME -> "Fortsetzen"
                ReadyMenuItem.FAVORITES -> "Favoriten"
                ReadyMenuItem.QUICK_LOOP -> "Rundtour"
                ReadyMenuItem.FREE_RIDE -> "Freie Fahrt"
            }
        },
        quickLoopRowLabel = {
            when (it) {
                QuickLoopRow.LENGTH -> "Länge"
                QuickLoopRow.CURVINESS -> "Kurvigkeit"
                QuickLoopRow.HEADING -> "Richtung"
                QuickLoopRow.AVOID -> "Meiden"
                QuickLoopRow.START -> "START"
                QuickLoopRow.BACK -> "Zur Karte"
            }
        },
        arrivalItemLabel = {
            when (it) {
                ArrivalMenuItem.SAVE_RIDE -> "Fahrt speichern"
                ArrivalMenuItem.PARK_HERE -> "Hier parken"
                ArrivalMenuItem.FAVORITES -> "Favoriten"
                ArrivalMenuItem.BACK_TO_MAP -> "Zur Karte"
            }
        },
        profileLabel = {
            when (it) {
                RouteProfile.FASTEST -> "Schnell"
                RouteProfile.CURVY -> "Kurvig"
                RouteProfile.EXTRA_CURVY -> "Extra kurvig"
                RouteProfile.WALK_DIRECT -> "Zu Fuß"
                RouteProfile.WALK_SCENIC -> "Spaziergang"
            }
        },
    )
}

/**
 * Pure-JVM 8-language spoken turn-by-turn TTS formatter supporting Metric, Imperial US, and Imperial UK.
 */
object GuidanceVoiceStrings {

    fun offRoute(language: AppLanguage): String = when (language.resolve()) {
        AppLanguage.ES -> "Fuera de ruta, recalculando"
        AppLanguage.FR -> "Hors itinéraire, recalcul en cours"
        AppLanguage.IT -> "Fuori percorso, ricalcolo in corso"
        AppLanguage.JA -> "ルートを外れました。再検索します"
        AppLanguage.PT_PT -> "Fora de rota, a recalcular"
        AppLanguage.PT_BR -> "Fora da rota, recalculando"
        AppLanguage.DE -> "Route verlassen, Neuberechnung"
        else -> "Off route, recalculating"
    }

    fun arrived(language: AppLanguage): String = when (language.resolve()) {
        AppLanguage.ES -> "Has llegado a tu destino"
        AppLanguage.FR -> "Vous êtes arrivé à destination"
        AppLanguage.IT -> "Sei arrivato a destinazione"
        AppLanguage.JA -> "目的地に到着しました"
        AppLanguage.PT_PT -> "Chegou ao seu destino"
        AppLanguage.PT_BR -> "Você chegou ao seu destino"
        AppLanguage.DE -> "Sie haben Ihr Ziel erreicht"
        else -> "You have arrived at your destination"
    }

    fun defaultStepLabel(type: ManeuverType, language: AppLanguage): String = when (type) {
        ManeuverType.ROUNDABOUT -> when (language.resolve()) {
            AppLanguage.ES -> "Rotonda"
            AppLanguage.FR -> "Rond-point"
            AppLanguage.IT -> "Rotatoria"
            AppLanguage.JA -> "ロータリー"
            AppLanguage.PT_PT -> "Rotunda"
            AppLanguage.PT_BR -> "Rotatória"
            AppLanguage.DE -> "Kreisverkehr"
            else -> "Roundabout"
        }
        ManeuverType.ARRIVE -> when (language.resolve()) {
            AppLanguage.ES -> "Destino"
            AppLanguage.FR -> "Destination"
            AppLanguage.IT -> "Destinazione"
            AppLanguage.JA -> "目的地"
            AppLanguage.PT_PT, AppLanguage.PT_BR -> "Destino"
            AppLanguage.DE -> "Ziel"
            else -> "Destination"
        }
        else -> ""
    }

    fun testPrompt(language: AppLanguage, units: DisplayUnits): String {
        val dist = formatSpokenDistance(300, units, language)
        return when (language.resolve()) {
            AppLanguage.ES -> "En $dist, gira a la derecha. Radar de velocidad delante."
            AppLanguage.FR -> "Dans $dist, tournez à droite. Radar fixe devant."
            AppLanguage.IT -> "Tra $dist, svolta a destra. Autovelox avanti."
            AppLanguage.JA -> "${dist}先、右折です。前方に速度取締機があります。"
            AppLanguage.PT_PT -> "Em $dist, vire à direita. Radar de velocidade à frente."
            AppLanguage.PT_BR -> "Em $dist, vire à direita. Radar de velocidade à frente."
            AppLanguage.DE -> "In $dist rechts abbiegen. Blitzer voraus."
            else -> "In $dist, turn right. Speed camera ahead."
        }
    }

    fun turnPhrase(
        type: ManeuverType,
        roundaboutExit: Int?,
        distanceMeters: Int?,
        language: AppLanguage,
        units: DisplayUnits,
    ): String {
        val lang = language.resolve()
        val action = maneuverAction(type, roundaboutExit, lang)
        if (distanceMeters == null) {
            return if (lang == AppLanguage.JA) action else action.replaceFirstChar { it.uppercase() }
        }
        val dist = formatSpokenDistance(distanceMeters, units, lang)
        return when (lang) {
            AppLanguage.ES -> "En $dist, $action"
            AppLanguage.FR -> "Dans $dist, $action"
            AppLanguage.IT -> "Tra $dist, $action"
            AppLanguage.JA -> "${dist}先、$action"
            AppLanguage.PT_PT, AppLanguage.PT_BR -> "Em $dist, $action"
            AppLanguage.DE -> "In $dist $action"
            else -> "In $dist, $action"
        }
    }

    fun hazardPhrase(
        type: HazardType,
        distanceMeters: Int,
        limitKmh: Int?,
        language: AppLanguage,
        units: DisplayUnits,
    ): String {
        val lang = language.resolve()
        val dist = formatSpokenDistance(distanceMeters, units, lang)
        val kind = when (lang) {
            AppLanguage.ES -> when (type) {
                HazardType.FIXED_SPEED_CAMERA -> "Radar de velocidad"
                HazardType.AVERAGE_SPEED_ZONE -> "Radar de tramo"
                HazardType.RED_LIGHT_CAMERA -> "Radar de semáforo"
                HazardType.LEVEL_CROSSING -> "Paso a nivel"
                HazardType.SPEED_BUMP -> "Resalto"
            }
            AppLanguage.FR -> when (type) {
                HazardType.FIXED_SPEED_CAMERA -> "Radar fixe"
                HazardType.AVERAGE_SPEED_ZONE -> "Radar tronçon"
                HazardType.RED_LIGHT_CAMERA -> "Radar de feu rouge"
                HazardType.LEVEL_CROSSING -> "Passage à niveau"
                HazardType.SPEED_BUMP -> "Ralentisseur"
            }
            AppLanguage.IT -> when (type) {
                HazardType.FIXED_SPEED_CAMERA -> "Autovelox"
                HazardType.AVERAGE_SPEED_ZONE -> "Tutor velocità media"
                HazardType.RED_LIGHT_CAMERA -> "Telecamera semaforo"
                HazardType.LEVEL_CROSSING -> "Passaggio a livello"
                HazardType.SPEED_BUMP -> "Dosso"
            }
            AppLanguage.JA -> when (type) {
                HazardType.FIXED_SPEED_CAMERA -> "速度取締機"
                HazardType.AVERAGE_SPEED_ZONE -> "区間速度取締"
                HazardType.RED_LIGHT_CAMERA -> "信号監視カメラ"
                HazardType.LEVEL_CROSSING -> "踏切"
                HazardType.SPEED_BUMP -> "減速帯"
            }
            AppLanguage.PT_PT -> when (type) {
                HazardType.FIXED_SPEED_CAMERA -> "Radar de velocidade"
                HazardType.AVERAGE_SPEED_ZONE -> "Radar de velocidade média"
                HazardType.RED_LIGHT_CAMERA -> "Radar de semáforo"
                HazardType.LEVEL_CROSSING -> "Passagem de nível"
                HazardType.SPEED_BUMP -> "Lomba"
            }
            AppLanguage.PT_BR -> when (type) {
                HazardType.FIXED_SPEED_CAMERA -> "Radar de velocidade"
                HazardType.AVERAGE_SPEED_ZONE -> "Trecho de velocidade média"
                HazardType.RED_LIGHT_CAMERA -> "Radar de semáforo"
                HazardType.LEVEL_CROSSING -> "Passagem de nível"
                HazardType.SPEED_BUMP -> "Lombada"
            }
            AppLanguage.DE -> when (type) {
                HazardType.FIXED_SPEED_CAMERA -> "Blitzer"
                HazardType.AVERAGE_SPEED_ZONE -> "Abschnittskontrolle"
                HazardType.RED_LIGHT_CAMERA -> "Ampelblitzer"
                HazardType.LEVEL_CROSSING -> "Bahnübergang"
                HazardType.SPEED_BUMP -> "Bremsschwelle"
            }
            else -> when (type) {
                HazardType.FIXED_SPEED_CAMERA -> "Speed camera"
                HazardType.AVERAGE_SPEED_ZONE -> "Average speed zone"
                HazardType.RED_LIGHT_CAMERA -> "Red light camera"
                HazardType.LEVEL_CROSSING -> "Level crossing"
                HazardType.SPEED_BUMP -> "Speed bump"
            }
        }
        val limitStr = limitKmh?.let { rawKmh ->
            val v = UnitFormatter.speedLimitDisplayValue(rawKmh, units)
            when (lang) {
                AppLanguage.ES -> ", límite $v"
                AppLanguage.FR -> ", limite $v"
                AppLanguage.IT -> ", limite $v"
                AppLanguage.JA -> "、制限速度$v"
                AppLanguage.PT_PT, AppLanguage.PT_BR -> ", limite $v"
                AppLanguage.DE -> ", Limit $v"
                else -> ", limit $v"
            }
        } ?: ""

        return when (lang) {
            AppLanguage.ES -> "$kind en $dist$limitStr"
            AppLanguage.FR -> "$kind dans $dist$limitStr"
            AppLanguage.IT -> "$kind tra $dist$limitStr"
            AppLanguage.JA -> "${dist}先に${kind}${limitStr}"
            AppLanguage.PT_PT, AppLanguage.PT_BR -> "$kind em $dist$limitStr"
            AppLanguage.DE -> "$kind in $dist$limitStr"
            else -> "$kind in $dist$limitStr"
        }
    }

    private fun maneuverAction(type: ManeuverType, exit: Int?, lang: AppLanguage): String = when (lang) {
        AppLanguage.ES -> when (type) {
            ManeuverType.LEFT -> "gira a la izquierda"
            ManeuverType.SHARP_LEFT -> "giro cerrado a la izquierda"
            ManeuverType.SLIGHT_LEFT -> "mantente a la izquierda"
            ManeuverType.RIGHT -> "gira a la derecha"
            ManeuverType.SHARP_RIGHT -> "giro cerrado a la derecha"
            ManeuverType.SLIGHT_RIGHT -> "mantente a la derecha"
            ManeuverType.UTURN -> "haz un cambio de sentido"
            ManeuverType.ROUNDABOUT -> if (exit != null) "toma la salida $exit en la rotonda" else "entra en la rotonda"
            ManeuverType.ARRIVE -> "llegas a tu destino"
            ManeuverType.STRAIGHT -> "sigue recto"
        }
        AppLanguage.FR -> when (type) {
            ManeuverType.LEFT -> "tournez à gauche"
            ManeuverType.SHARP_LEFT -> "tournez fortement à gauche"
            ManeuverType.SLIGHT_LEFT -> "serrez à gauche"
            ManeuverType.RIGHT -> "tournez à droite"
            ManeuverType.SHARP_RIGHT -> "tournez fortement à droite"
            ManeuverType.SLIGHT_RIGHT -> "serrez à droite"
            ManeuverType.UTURN -> "faites demi-tour"
            ManeuverType.ROUNDABOUT -> if (exit != null) "prenez la sortie $exit au rond-point" else "entrez dans le rond-point"
            ManeuverType.ARRIVE -> "arrivez à destination"
            ManeuverType.STRAIGHT -> "continuez tout droit"
        }
        AppLanguage.IT -> when (type) {
            ManeuverType.LEFT -> "svolta a sinistra"
            ManeuverType.SHARP_LEFT -> "svolta a gomito a sinistra"
            ManeuverType.SLIGHT_LEFT -> "tieni la sinistra"
            ManeuverType.RIGHT -> "svolta a destra"
            ManeuverType.SHARP_RIGHT -> "svolta a gomito a destra"
            ManeuverType.SLIGHT_RIGHT -> "tieni la destra"
            ManeuverType.UTURN -> "fai inversione a U"
            ManeuverType.ROUNDABOUT -> if (exit != null) "prendi l'uscita $exit alla rotatoria" else "entra in rotatoria"
            ManeuverType.ARRIVE -> "arrivi a destinazione"
            ManeuverType.STRAIGHT -> "prosegui dritto"
        }
        AppLanguage.JA -> when (type) {
            ManeuverType.LEFT -> "左折です"
            ManeuverType.SHARP_LEFT -> "大きく左に曲がります"
            ManeuverType.SLIGHT_LEFT -> "斜め左方向です"
            ManeuverType.RIGHT -> "右折です"
            ManeuverType.SHARP_RIGHT -> "大きく右に曲がります"
            ManeuverType.SLIGHT_RIGHT -> "斜め右方向です"
            ManeuverType.UTURN -> "Uターンします"
            ManeuverType.ROUNDABOUT -> if (exit != null) "ロータリーの${exit}番目の出口です" else "ロータリーに入ります"
            ManeuverType.ARRIVE -> "目的地です"
            ManeuverType.STRAIGHT -> "直進です"
        }
        AppLanguage.PT_PT -> when (type) {
            ManeuverType.LEFT -> "vire à esquerda"
            ManeuverType.SHARP_LEFT -> "curva apertada à esquerda"
            ManeuverType.SLIGHT_LEFT -> "mantenha-se à esquerda"
            ManeuverType.RIGHT -> "vire à direita"
            ManeuverType.SHARP_RIGHT -> "curva apertada à direita"
            ManeuverType.SLIGHT_RIGHT -> "mantenha-se à direita"
            ManeuverType.UTURN -> "faça inversão de marcha"
            ManeuverType.ROUNDABOUT -> if (exit != null) "saia na saída $exit da rotunda" else "entre na rotunda"
            ManeuverType.ARRIVE -> "chegue ao destino"
            ManeuverType.STRAIGHT -> "siga em frente"
        }
        AppLanguage.PT_BR -> when (type) {
            ManeuverType.LEFT -> "vire à esquerda"
            ManeuverType.SHARP_LEFT -> "curva fechada à esquerda"
            ManeuverType.SLIGHT_LEFT -> "mantenha-se à esquerda"
            ManeuverType.RIGHT -> "vire à direita"
            ManeuverType.SHARP_RIGHT -> "curva fechada à direita"
            ManeuverType.SLIGHT_RIGHT -> "mantenha-se à direita"
            ManeuverType.UTURN -> "faça o retorno"
            ManeuverType.ROUNDABOUT -> if (exit != null) "pegue a saída $exit na rotatória" else "entre na rotatória"
            ManeuverType.ARRIVE -> "chegue ao destino"
            ManeuverType.STRAIGHT -> "siga em frente"
        }
        AppLanguage.DE -> when (type) {
            ManeuverType.LEFT -> "links abbiegen"
            ManeuverType.SHARP_LEFT -> "scharf links abbiegen"
            ManeuverType.SLIGHT_LEFT -> "links halten"
            ManeuverType.RIGHT -> "rechts abbiegen"
            ManeuverType.SHARP_RIGHT -> "scharf rechts abbiegen"
            ManeuverType.SLIGHT_RIGHT -> "rechts halten"
            ManeuverType.UTURN -> "bitte wenden"
            ManeuverType.ROUNDABOUT -> if (exit != null) "im Kreisverkehr Ausfahrt $exit nehmen" else "in den Kreisverkehr einfahren"
            ManeuverType.ARRIVE -> "Ziel erreicht"
            ManeuverType.STRAIGHT -> "geradeaus weiterfahren"
        }
        else -> when (type) {
            ManeuverType.LEFT -> "turn left"
            ManeuverType.SHARP_LEFT -> "sharp left"
            ManeuverType.SLIGHT_LEFT -> "keep left"
            ManeuverType.RIGHT -> "turn right"
            ManeuverType.SHARP_RIGHT -> "sharp right"
            ManeuverType.SLIGHT_RIGHT -> "keep right"
            ManeuverType.UTURN -> "make a U-turn"
            ManeuverType.ROUNDABOUT -> if (exit != null) "take exit $exit at the roundabout" else "enter the roundabout"
            ManeuverType.ARRIVE -> "arrive at destination"
            ManeuverType.STRAIGHT -> "continue straight"
        }
    }

    fun formatSpokenDistance(meters: Int, units: DisplayUnits, language: AppLanguage): String {
        val sd = UnitFormatter.spokenDistance(meters, units)
        val lang = language.resolve()
        val sep = when (lang) {
            AppLanguage.ES, AppLanguage.FR, AppLanguage.IT, AppLanguage.PT_PT, AppLanguage.PT_BR, AppLanguage.DE -> ","
            else -> "."
        }
        val numText = if (sd.decimalTenths != null) "${sd.wholeValue}$sep${sd.decimalTenths}" else "${sd.wholeValue}"
        val singular = sd.decimalTenths == null && sd.wholeValue == 1
        val unitWord = when (lang) {
            AppLanguage.ES -> when (sd.unit) {
                SpokenDistanceUnit.METERS -> "metros"
                SpokenDistanceUnit.KILOMETERS -> if (singular) "kilómetro" else "kilómetros"
                SpokenDistanceUnit.FEET -> "pies"
                SpokenDistanceUnit.YARDS -> "yardas"
                SpokenDistanceUnit.MILES -> if (singular) "milla" else "millas"
            }
            AppLanguage.FR -> when (sd.unit) {
                SpokenDistanceUnit.METERS -> "mètres"
                SpokenDistanceUnit.KILOMETERS -> if (singular) "kilomètre" else "kilomètres"
                SpokenDistanceUnit.FEET -> "pieds"
                SpokenDistanceUnit.YARDS -> "yards"
                SpokenDistanceUnit.MILES -> if (singular) "mile" else "miles"
            }
            AppLanguage.IT -> when (sd.unit) {
                SpokenDistanceUnit.METERS -> "metri"
                SpokenDistanceUnit.KILOMETERS -> if (singular) "chilometro" else "chilometri"
                SpokenDistanceUnit.FEET -> "piedi"
                SpokenDistanceUnit.YARDS -> "iarde"
                SpokenDistanceUnit.MILES -> if (singular) "miglio" else "miglia"
            }
            AppLanguage.JA -> when (sd.unit) {
                SpokenDistanceUnit.METERS -> "メートル"
                SpokenDistanceUnit.KILOMETERS -> "キロ"
                SpokenDistanceUnit.FEET -> "フィート"
                SpokenDistanceUnit.YARDS -> "ヤード"
                SpokenDistanceUnit.MILES -> "マイル"
            }
            AppLanguage.PT_PT, AppLanguage.PT_BR -> when (sd.unit) {
                SpokenDistanceUnit.METERS -> "metros"
                SpokenDistanceUnit.KILOMETERS -> if (singular) "quilómetro" else "quilómetros"
                SpokenDistanceUnit.FEET -> "pés"
                SpokenDistanceUnit.YARDS -> "jardas"
                SpokenDistanceUnit.MILES -> if (singular) "milha" else "milhas"
            }.let {
                if (lang == AppLanguage.PT_BR && sd.unit == SpokenDistanceUnit.KILOMETERS) {
                    if (singular) "quilômetro" else "quilômetros"
                } else it
            }
            AppLanguage.DE -> when (sd.unit) {
                SpokenDistanceUnit.METERS -> "Metern"
                SpokenDistanceUnit.KILOMETERS -> if (singular) "Kilometer" else "Kilometern"
                SpokenDistanceUnit.FEET -> "Fuß"
                SpokenDistanceUnit.YARDS -> "Yards"
                SpokenDistanceUnit.MILES -> if (singular) "Meile" else "Meilen"
            }
            else -> when (sd.unit) {
                SpokenDistanceUnit.METERS -> "meters"
                SpokenDistanceUnit.KILOMETERS -> if (singular) "kilometer" else "kilometers"
                SpokenDistanceUnit.FEET -> "feet"
                SpokenDistanceUnit.YARDS -> "yards"
                SpokenDistanceUnit.MILES -> if (singular) "mile" else "miles"
            }
        }
        return if (lang == AppLanguage.JA) "$numText$unitWord" else "$numText $unitWord"
    }
}
