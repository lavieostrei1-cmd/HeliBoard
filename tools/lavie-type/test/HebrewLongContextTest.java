// SPDX-License-Identifier: GPL-3.0-only
import helium314.keyboard.latin.touch.HebrewLongContext;
import helium314.keyboard.latin.touch.HebrewTouchDecoder;
import helium314.keyboard.latin.touch.HebrewTouchDecoder.Geometry;
import java.util.*;
import java.nio.file.*;

/** Reproduce actual JVM inference and compare candidate priors on synthetic tap traces. */
public final class HebrewLongContextTest {
    public static void main(String[] args)throws Exception{
        HebrewLongContext model=new HebrewLongContext();
        int[] ctx={28,28,28,28,28,28,28,28,'כ'-'א','ת'-'א','ב'-'א',27};
        float[] expected=model.inferTokens(ctx).clone();
        // Cross-checked against the NumPy training model's known test vector.
        if(Math.abs(expected[0]-1.3483478f)>1e-4f || Math.abs(expected[1]-1.7127712f)>1e-4f
                || Math.abs(expected[10]+8.66604f)>1e-4f)
            throw new AssertionError("exported model logit parity");
        float[] again=model.inferTokens(ctx);
        if(!Arrays.equals(expected,again))throw new AssertionError("nondeterministic state");
        model.clear();
        if(!Arrays.equals(expected,model.inferTokens(ctx)))throw new AssertionError("state not cleared");
        String sequence="היום אני כתב";
        int[] seq=sequence.chars().map(c->c==' '?27:c-'א').toArray();
        if(!Arrays.equals(model.inferTokens(seq).clone(),model.infer("כתב","אני","היום",null)))
            throw new AssertionError("context construction mismatch");
        if(args.length==0){System.out.println("logits "+Arrays.toString(expected));return;}
        Geometry[] geom=HebrewTouchDecoderTest.geometry();
        List<String> lines=Files.readAllLines(Path.of(args[0]));
        String[] names={"base-mlp","blend-half","lstm-only","integrated-guarded-blend"};
        for(float shift:new float[]{0,-.18f,.18f}){
            Random rng=new Random(25503);
            HebrewTouchDecoder d=new HebrewTouchDecoder();d.setGeometry(geom);
            for(int i=0;i<500;i++){
                Geometry k=geom[rng.nextInt(geom.length)];
                d.observeConfirmed(k.code,k.x+shift+(float)rng.nextGaussian()*.20f,k.y+(float)rng.nextGaussian()*.20f);
            }
            HebrewTouchDecoderTest.Stats[] stats=new HebrewTouchDecoderTest.Stats[names.length];
            for(int i=0;i<stats.length;i++)stats[i]=new HebrewTouchDecoderTest.Stats(lines.size());
            int[] tokens=new int[12];
            for(int i=0;i<1200;i++)model.inferTokens(ctx);
            long[] inferTimes=new long[lines.size()];int n=0;
            for(String line:lines){
                String[] parts=line.split("\t",-1);
                int target=parts[1].charAt(0);for(int i=0;i<12;i++)tokens[i]=parts[2].charAt(i)=='#'?28:parts[2].charAt(i)==' '?27:parts[2].charAt(i)-'א';
                Geometry k=HebrewTouchDecoderTest.key(geom,target);boolean fast=rng.nextBoolean();float sigma=fast?.29f:.19f;
                float x=k.x+shift+(float)rng.nextGaussian()*sigma,y=k.y+(float)rng.nextGaussian()*sigma;
                int literal=HebrewTouchDecoderTest.literal(geom,x,y);
                long start=System.nanoTime();
                float[] logits=model.inferTokens(tokens);inferTimes[n++]=System.nanoTime()-start;
                for(int m=0;m<names.length;m++){
                    start=System.nanoTime();
                    int decoded=m==3
                            ? d.decodeWithLongContext(literal,x,y,parts[0],fast,null,
                                    parts.length>3?parts[3]:null,parts.length>4?parts[4]:null,parts.length>5?parts[5]:null)
                            : d.decodeWithPrior(literal,x,y,parts[0],fast,null,false,true,logits,m*.5f);
                    stats[m].add(target,literal,decoded,System.nanoTime()-start);
                }
                model.clear();
            }
            Arrays.sort(inferTimes);
            System.out.printf(Locale.ROOT,"shift=%.2f LSTM inference host p95_us=%.2f%n",shift,inferTimes[(int)(n*.95)]/1000.0);
            for(int i=0;i<names.length;i++)stats[i].print(names[i]);
        }
    }
}
