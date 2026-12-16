package btools.router;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Clean package-private accessor for BRouter's VoiceHintList without reflection.
 */
public final class KawahariVoiceHintReader {
    public static final class RawHint {
        public final int cmd;
        public final int indexInTrack;
        public final int roundaboutExit;
        public final String wayKeyValues;

        public RawHint(int cmd, int indexInTrack, int roundaboutExit, String wayKeyValues) {
            this.cmd = cmd;
            this.indexInTrack = indexInTrack;
            this.roundaboutExit = roundaboutExit;
            this.wayKeyValues = wayKeyValues != null ? wayKeyValues : "";
        }
    }

    private KawahariVoiceHintReader() {}

    public static List<RawHint> extractHints(OsmTrack track) {
        if (track == null || track.voiceHints == null || track.voiceHints.list == null) {
            return Collections.emptyList();
        }
        List<RawHint> out = new ArrayList<>(track.voiceHints.list.size());
        for (VoiceHint vh : track.voiceHints.list) {
            String tags = (vh.goodWay != null && vh.goodWay.wayKeyValues != null)
                    ? vh.goodWay.wayKeyValues
                    : "";
            if (tags.isEmpty() && track.nodes != null && vh.indexInTrack >= 0 && vh.indexInTrack < track.nodes.size()) {
                OsmPathElement node = track.nodes.get(vh.indexInTrack);
                if (node != null && node.message != null && node.message.wayKeyValues != null) {
                    tags = node.message.wayKeyValues;
                }
            }
            out.add(new RawHint(vh.cmd, vh.indexInTrack, vh.roundaboutExit, tags));
        }
        return out;
    }
}
