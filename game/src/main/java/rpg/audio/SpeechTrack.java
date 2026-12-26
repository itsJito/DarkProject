package rpg.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** One clock for the subtitle prefix, vowel shape and positional voice. */
public final class SpeechTrack {
    public record Beat(int end, double at, int mouth, int slice, float pitch, float gain) {}
    private static final Pattern WORD=Pattern.compile("\\S+");
    public final List<Beat> beats=new ArrayList<>();
    public final String raw,text;
    public final double start;
    public int cursor;
    public double lastSound=-10;
    public SpeechTrack(String line,long id,double start) { this(line,id,start,1); }
    /** pace: .5 says it twice as quick. */
    public SpeechTrack(String line,long id,double start,double pace) {
        this.start=start;
        raw=line;
        text=line.replaceAll("<[^>]+>|\\[(?:/?(?:color|b|i)|color=[^\\]]*)\\]","").strip();
        var words=WORD.matcher(text);
        double clock=0;
        float profile=.93f+Math.floorMod(id*37,15)*.01f;
        while(words.find()) {
            String word=words.group(), lower=word.toLowerCase(Locale.ROOT);
            int hash=lower.hashCode(), count=word.codePointCount(0,word.length());
            int vowels=(int)lower.codePoints().filter(c->"aeiouy".indexOf(c)>=0).count();
            boolean spell=word.codePoints().anyMatch(Character::isDigit) ||
                    count>1 && count<=5 && word.equals(word.toUpperCase(Locale.ROOT));
            double length=Math.clamp(.055+.066*Math.max(1,vowels)+.022*count,.09,.63);
            double step=spell?.071:Math.clamp(length/count,.038,.078);
            boolean ask=word.endsWith("?"), loud=word.endsWith("!"), stop=word.endsWith(".");
            float base=profile*(.94f+Math.floorMod(hash,13)*.01f);
            for(int i=0,k=0;i<word.length();k++) {
                int cp=word.codePointAt(i), c=Character.toLowerCase(cp);
                i+=Character.charCount(cp);
                while(i<word.length() && Character.getType(word.codePointAt(i))==Character.NON_SPACING_MARK)
                    i+=Character.charCount(word.codePointAt(i));
                boolean voiced=Character.isLetterOrDigit(c);
                int mouth=!voiced?0:"ao".indexOf(c)>=0?3:"eiuy".indexOf(c)>=0?2:"mbp".indexOf(c)>=0?0:1;
                float contour=1+(ask?.22f:stop?-.14f:loud?.09f:0)*(k+1)/count;
                beats.add(new Beat(words.start()+i,clock*pace,mouth,voiced?Math.floorMod(hash+c+k,8):-1,
                        base*contour,loud?.29f:spell?.24f:.20f));
                clock+=voiced?step:",;:".indexOf(c)>=0?.115:.035;
            }
            clock+=ask||stop||loud?.16:.032;
        }
    }
    public int index(double now) {
        int lo=0,hi=beats.size();
        while(lo<hi) {
            int m=(lo+hi)>>>1;
            if(beats.get(m).at<=now-start) lo=m+1; else hi=m;
        }
        return lo;
    }
    public String prefix(double now) {
        int i=index(now);
        return i==0?"":text.substring(0,beats.get(i-1).end);
    }
    public int mouth(double now) {
        int i=index(now);
        if(i==0) return 0;
        Beat b=beats.get(i-1);
        return now-start-b.at<.083?b.mouth:0;
    }
    public double duration() { return beats.isEmpty()?0:beats.get(beats.size()-1).at+.65; }
}
