package rpg.audio;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeechTrackTest {
    @Test void lettersAndLipsShareOneClock() {
        var a=new SpeechTrack("<b>OK</b> 42 caf\u00e9? \u6771\u4eac!",42,0);
        assertEquals(a.beats,new SpeechTrack("OK 42 caf\u00e9? \u6771\u4eac!",42,0).beats);
        assertEquals("O",a.prefix(0));
        assertEquals(3,a.mouth(0));
        assertEquals("OK 42 caf\u00e9? \u6771\u4eac!",a.prefix(10));
        assertEquals(0,a.mouth(10));
        assertEquals(10,a.beats.stream().filter(b->b.slice()>=0).count());
        for(int i=1;i<a.beats.size();i++) assertTrue(a.beats.get(i).at()-a.beats.get(i-1).at()>.03);
    }
    @Test void syntheticVoicesAreBoundedAndFade() {
        for(int v=0;v<8;v++) for(int k=0;k<8;k++) {
            float[] pcm=Sfx.syllable(v,k);
            assertEquals(0,pcm[0],1e-6);
            assertEquals(0,pcm[pcm.length-1],1e-6);
            float peak=0;
            for(float x:pcm) peak=Math.max(peak,Math.abs(x));
            assertTrue(peak>.1 && peak<1);
        }
    }
    @Test void punctuationShapesProsody() {
        var q=new SpeechTrack("hello?",11,0);
        var end=new SpeechTrack("hello.",11,0);
        assertTrue(q.beats.get(4).pitch()>end.beats.get(4).pitch());
        assertTrue(new SpeechTrack("hello!",11,0).beats.getFirst().gain()>q.beats.getFirst().gain());
    }
}
