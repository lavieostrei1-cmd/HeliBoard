// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.touch;

import java.util.Arrays;

/**
 * Bounded local neural character/touch decoder for ordinary Hebrew taps.
 * No Android dependencies, dictionary queries, text persistence or network.
 * Coordinates are in physical keyboard space, normalized per actual key.
 * The original touch coordinates still go to the existing native decoder.
 */
public final class HebrewTouchDecoder {
    public static final int LETTERS = 27;
    private static final int PAD = 27;
    private static final int FIRST = '\u05d0';
    private static final int WINDOW = 4;

    public static final class Geometry {
        public final int code;
        public final float x, y, width, height;
        public Geometry(int code, float centerX, float centerY, float width, float height) {
            this.code = code;
            this.x = centerX;
            this.y = centerY;
            this.width = width;
            this.height = height;
        }
    }

    private final float[] hidden = new float[HebrewTouchWeights.LM_HIDDEN];
    private final float[] logits = new float[LETTERS];
    private final float[] spatialHidden = new float[8];
    private final float[] xMean = new float[LETTERS], yMean = new float[LETTERS];
    private final int[] count = new int[LETTERS];
    private final int[] alternatives = new int[3];
    private final float[] alternativeScores = new float[3];
    private Geometry[] keys = new Geometry[0];
    private HebrewLongContext longContext;
    private int globalCount;
    private float globalX, globalY;

    public static boolean isHebrew(int code) {
        return code >= FIRST && code < FIRST + LETTERS;
    }

    public static boolean isHebrewWord(String word) {
        if (word == null || word.isEmpty()) return false;
        for (int i=0;i<word.length();i++) if (!isHebrew(word.charAt(i))) return false;
        return true;
    }

    public void setGeometry(Geometry[] geometry) {
        keys = geometry.clone();
        clearLearning();
    }

    /** Clear all learned aggregates and transient candidates. Never stores key sequences. */
    public void clearLearning() {
        Arrays.fill(count,0);
        Arrays.fill(xMean,0);
        Arrays.fill(yMean,0);
        globalCount=0;
        globalX=globalY=0;
        clearCandidates();
        if(longContext!=null)longContext.clear();
    }

    public void clearCandidates() {
        Arrays.fill(alternatives,0);
        Arrays.fill(alternativeScores,Float.NEGATIVE_INFINITY);
        Arrays.fill(hidden,0);
        Arrays.fill(logits,0);
        Arrays.fill(spatialHidden,0);
    }

    private Geometry find(int code) {
        for (Geometry key:keys) if (key.code==code) return key;
        return null;
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static float clip(float v,float min,float max) {
        return Math.max(min,Math.min(max,v));
    }

    /** Explicit user choice only; input raw points are not copied or retained. */
    public void observeConfirmed(int code, float touchX, float touchY) {
        Geometry key=find(code);
        if (key==null || key.width<=0 || key.height<=0 || !isHebrew(code)
                || !finite(touchX) || !finite(touchY)) return;
        float dx=(touchX-key.x)/key.width, dy=(touchY-key.y)/key.height;
        if (Math.abs(dx)>.8f || Math.abs(dy)>.8f) return;
        dx=clip(dx,-.35f,.35f);dy=clip(dy,-.35f,.35f);
        int i=code-FIRST;
        int n=Math.min(32,++count[i]); count[i]=n;
        xMean[i]+=(dx-xMean[i])/n;
        yMean[i]+=(dy-yMean[i])/n;
        globalCount=Math.min(64,globalCount+1);
        globalX+=(dx-globalX)/globalCount; globalY+=(dy-globalY)/globalCount;
    }

    /**
     * Versioned aggregate only: counts and normalized mean offsets, never
     * samples, words, order or timestamps. Disk snapshots require a minimum
     * of 12 confirmations overall and 4 per key; disk offsets are quantized
     * to 2% of the corresponding key size.
     */
    public String exportAggregate(boolean forDisk) {
        if (forDisk && globalCount < 12) return null;
        StringBuilder result = new StringBuilder(400);
        result.append("1;");
        appendAggregate(result, globalCount, globalX, globalY, forDisk, 12);
        for (int i=0;i<LETTERS;i++) {
            result.append(';');
            appendAggregate(result, count[i], xMean[i], yMean[i], forDisk, 4);
        }
        return result.toString();
    }

    private static void appendAggregate(StringBuilder out, int n, float x, float y,
                                        boolean forDisk, int minimum) {
        if (forDisk && n < minimum) { n=0; x=y=0; }
        int qx=forDisk?Math.round(x*50)*20:Math.round(x*1000);
        int qy=forDisk?Math.round(y*50)*20:Math.round(y*1000);
        out.append(n).append(',').append(qx).append(',').append(qy);
    }

    /** Reject malformed or out-of-bounds state in its entirety. */
    public boolean restoreAggregate(String encoded) {
        clearLearning();
        if (encoded==null || encoded.length()>2000) return false;
        String[] rows=encoded.split(";",-1);
        if (rows.length!=LETTERS+2 || !"1".equals(rows[0])) return false;
        int[] counts=new int[LETTERS+1], xs=new int[LETTERS+1], ys=new int[LETTERS+1];
        try {
            for (int i=0;i<counts.length;i++) {
                String[] cols=rows[i+1].split(",",-1);
                if (cols.length!=3) return false;
                counts[i]=Integer.parseInt(cols[0]);
                xs[i]=Integer.parseInt(cols[1]);ys[i]=Integer.parseInt(cols[2]);
                if (counts[i]<0 || counts[i]>(i==0?64:32)
                        || xs[i]<-360 || xs[i]>360 || ys[i]<-360 || ys[i]>360
                        || (counts[i]==0 && (xs[i]!=0 || ys[i]!=0))) return false;
                if (i>0 && counts[i]>counts[0]) return false;
            }
        } catch (NumberFormatException e) { return false; }
        globalCount=counts[0];globalX=clip(xs[0]/1000f,-.35f,.35f);globalY=clip(ys[0]/1000f,-.35f,.35f);
        for (int i=0;i<LETTERS;i++) {
            count[i]=counts[i+1];
            xMean[i]=clip(xs[i+1]/1000f,-.35f,.35f);
            yMean[i]=clip(ys[i+1]/1000f,-.35f,.35f);
        }
        return true;
    }

    /** Geometry-only fingerprint, never through an application, text, or user ID. */
    public static String profileId(Geometry[] geometry, int posture) {
        long hash=0xcbf29ce484222325L;
        hash=(hash^posture)*0x100000001b3L;
        for (Geometry key:geometry) {
            hash=(hash^key.code)*0x100000001b3L;
            hash=(hash^Float.floatToIntBits(key.x))*0x100000001b3L;
            hash=(hash^Float.floatToIntBits(key.y))*0x100000001b3L;
            hash=(hash^Float.floatToIntBits(key.width))*0x100000001b3L;
            hash=(hash^Float.floatToIntBits(key.height))*0x100000001b3L;
        }
        return Long.toHexString(hash);
    }

    private float bias(float[] means, float global, int i) {
        // Hierarchical backoff with a conservative zero prior and bounded offsets.
        float general=global*globalCount/(globalCount+16f);
        return clip((means[i]*count[i]+general*8)/(count[i]+8f),-.20f,.20f);
    }

    private void language(String prefix) {
        System.arraycopy(HebrewTouchWeights.LM_B0,0,hidden,0,hidden.length);
        int start=prefix.length()-WINDOW;
        for (int p=0;p<WINDOW;p++) {
            int at=start+p;
            int idx=at<0?PAD:prefix.charAt(at)-FIRST;
            int offset=(p*(LETTERS+1)+idx)*hidden.length;
            for (int h=0;h<hidden.length;h++) hidden[h]+=HebrewTouchWeights.LM_W0[offset+h];
        }
        System.arraycopy(HebrewTouchWeights.LM_B1,0,logits,0,LETTERS);
        for(int h=0;h<hidden.length;h++) {
            float a=Math.max(0,hidden[h]);
            for(int c=0;c<LETTERS;c++) logits[c]+=a*HebrewTouchWeights.LM_W1[h*LETTERS+c];
        }
    }

    private float spatial(float dx,float dy,boolean fast) {
        float z=HebrewTouchWeights.SP_B1[0];
        for(int h=0;h<spatialHidden.length;h++){
            float a=HebrewTouchWeights.SP_B0[h]+Math.abs(dx)*HebrewTouchWeights.SP_W0[h]
                    +Math.abs(dy)*HebrewTouchWeights.SP_W0[8+h]+(fast?1:0)*HebrewTouchWeights.SP_W0[16+h];
            spatialHidden[h]=Math.max(0,a);
            z+=spatialHidden[h]*HebrewTouchWeights.SP_W1[h];
        }
        return z;
    }

    private void rank(int code,float score) {
        for(int i=0;i<3;i++) if(score>alternativeScores[i]){
            for(int j=2;j>i;j--){alternatives[j]=alternatives[j-1];alternativeScores[j]=alternativeScores[j-1];}
            alternatives[i]=code;alternativeScores[i]=score;return;
        }
    }

    /**
     * Decode one physical tap. The literal letter is preserved when the
     * context is missing, the tap is deliberate, or the margin is too small.
     * Optional contextPrior is a bounded logit boost per Hebrew letter, based
     * on the existing engine's fresh asynchronous completion suggestions.
     */
    public int decode(int literal,float touchX,float touchY,String prefix,boolean fast,float[] contextPrior) {
        // Host benchmark preferred adaptive Gaussian spatial scoring over the
        // learned spatial MLP: fewer wrong overrides and better accuracy.
        // Keep the tiny learned spatial model available for controlled tests.
        return decodeForBenchmark(literal,touchX,touchY,prefix,fast,contextPrior,false,true);
    }

    /**
     * Long-prior fusion only for ambiguous taps with useful context.
     * Previous words come from the existing editor state, not a new text store.
     */
    public int decodeWithLongContext(int literal,float x,float y,String prefix,boolean fast,
                                     float[] contextPrior,CharSequence previous,CharSequence older,CharSequence oldest) {
        Geometry key=find(literal);
        if(key==null || key.width<=0 || key.height<=0 || !finite(x) || !finite(y) || !isHebrewWord(prefix)
                || prefix.length()<2 || (!HebrewLongContext.plain(previous) && prefix.length()<5)
                || (Math.abs((x-key.x)/key.width)<=.30f && Math.abs((y-key.y)/key.height)<=.30f))
            return decode(literal,x,y,prefix,fast,contextPrior);
        if(longContext==null)longContext=new HebrewLongContext();
        try {
            float[] learned=longContext.infer(prefix,previous,older,oldest);
            // A development-set comparison selected 50/50 fusion; retain the
            // existing conservative score caps, native confidence and literal.
            return decodeWithPrior(literal,x,y,prefix,fast,contextPrior,false,true,learned,.5f);
        } finally {
            longContext.clear();
        }
    }

    // Supports measured comparisons with a Gaussian spatial-only baseline.
    public int decodeForBenchmark(int literal,float touchX,float touchY,String prefix,boolean fast,
                                  float[] contextPrior,boolean useNeuralSpatial,boolean useLanguage) {
        return decodeWithPrior(literal,touchX,touchY,prefix,fast,contextPrior,useNeuralSpatial,useLanguage,null,0);
    }

    public int decodeWithPrior(int literal,float touchX,float touchY,String prefix,boolean fast,
                               float[] contextPrior,boolean useNeuralSpatial,boolean useLanguage,
                               float[] externalLogits,float blend) {
        clearCandidates();
        Geometry original=find(literal);
        if (original==null || !isHebrew(literal) || !isHebrewWord(prefix) || prefix.length()<2
                || !finite(touchX) || !finite(touchY)
                || original.width<=0 || original.height<=0) return literal;
        int li=literal-FIRST;
        float rawX=(touchX-original.x)/original.width, rawY=(touchY-original.y)/original.height;
        if(Math.abs(rawX)<=.30f && Math.abs(rawY)<=.30f) {rank(literal,0);return literal;}
        if(useLanguage) {
            language(prefix);
            if(externalLogits!=null && externalLogits.length==LETTERS) {
                float w=clip(blend,0,1);
                for(int c=0;c<LETTERS;c++)
                    if(finite(externalLogits[c])) logits[c]=(1-w)*logits[c]+w*externalLogits[c];
            }
        }
        float literalScore=Float.NEGATIVE_INFINITY;
        int best=literal;
        float bestScore=Float.NEGATIVE_INFINITY;
        for(Geometry candidate:keys) {
            int code=candidate.code;
            if(!isHebrew(code)||candidate.width<=0||candidate.height<=0) continue;
            int i=code-FIRST;
            float dx=(touchX-candidate.x)/candidate.width;
            float dy=(touchY-candidate.y)/candidate.height;
            if(code!=literal && (Math.abs(dx)>.78f || Math.abs(dy)>.78f)) continue;
            dx-=bias(xMean,globalX,i);dy-=bias(yMean,globalY,i);
            float score;
            if(useNeuralSpatial)score=spatial(dx,dy,fast);
            else {
                float sigma=fast?.26f:.17f;
                score=-(dx*dx+dy*dy)/(2*sigma*sigma);
            }
            if(useLanguage){
                score+=clip((logits[i]-logits[li])*.45f,-1.6f,1.6f);
                if(contextPrior!=null && contextPrior.length==LETTERS)
                    score+=clip(contextPrior[i]-contextPrior[li],-.6f,.6f);
            }
            if(code==literal)literalScore=score;
            rank(code,score);
            if(score>bestScore){best=code;bestScore=score;}
        }
        // Require clear evidence and a lead over BOTH the literal and the
        // second-best hypothesis. Do not let a strong LM alone win a center tap.
        if(best==literal || bestScore-literalScore<1.1f
                || bestScore-alternativeScores[1]<.55f) return literal;
        return best;
    }

    /** Copy N-best letter hypotheses out for tests/diagnostics, not logging. */
    public int alternative(int rank){return alternatives[rank];}
}
