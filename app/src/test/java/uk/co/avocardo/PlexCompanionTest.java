package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class PlexCompanionTest {
    private PlexCompanion.Frame f(long p,long at){
        PlexCompanion.Frame f=new PlexCompanion.Frame();f.player="player";f.server="server";f.key="42";f.kind="episode";f.title="Episode";f.series="Series";f.season=1;f.episode=2;f.position=p;f.duration=60000;f.at=at;f.state="playing";return f;
    }
    @Test public void requiresAdvancingMatchingVideo(){assertTrue(PlexCompanion.advancing(f(1000,1000),f(4000,4000)));assertFalse(PlexCompanion.advancing(f(1000,1000),f(1000,4000)));}
    @Test public void rejectsDifferentItem(){PlexCompanion.Frame b=f(4000,4000);b.key="43";assertFalse(PlexCompanion.advancing(f(1000,1000),b));}
    @Test public void rejectsIncompleteEpisode(){PlexCompanion.Frame b=f(4000,4000);b.series=null;assertFalse(b.complete());}
    @Test public void rejectsSensitiveLabels(){PlexCompanion.Frame b=f(4000,4000);b.title="https://example.org";assertFalse(b.complete());}
}
