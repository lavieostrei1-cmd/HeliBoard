// SPDX-License-Identifier: GPL-3.0-only
import helium314.keyboard.latin.touch.HebrewTouchDecoder;
import helium314.keyboard.latin.touch.HebrewTouchDecoder.Geometry;
import helium314.keyboard.latin.touch.HebrewTouchProfiles;
import java.util.*;
import java.nio.file.*;

/** Standalone host evaluation, no Android SDK. Feed public held-out prefixes only. */
public class HebrewTouchDecoderTest {
    static Geometry[] geometry() {
        String[] rows={"'-קראטוןםפ","שדגכעיחלךף","זסבהנמצתץ"};
        List<Geometry> keys=new ArrayList<>();
        for(int r=0;r<rows.length;r++) for(int c=0;c<rows[r].length();c++){
            int code=rows[r].charAt(c);
            if(HebrewTouchDecoder.isHebrew(code))
                keys.add(new Geometry(code,c+(r==2?.5f:0),r,1,1));
        }
        return keys.toArray(new Geometry[0]);
    }
    static Geometry key(Geometry[] g,int code){for(Geometry k:g)if(k.code==code)return k;throw new AssertionError();}
    static int literal(Geometry[] g,float x,float y) {
        int code=0;float best=Float.POSITIVE_INFINITY;
        for(Geometry k:g){float d=(x-k.x)*(x-k.x)+(y-k.y)*(y-k.y);if(d<best){best=d;code=k.code;}}
        return code;
    }
    static void require(boolean pass,String text){if(!pass)throw new AssertionError(text);}
    static final class Stats {
        long n,correct,rescue,harm,switched; long[] timing; int index;
        Stats(int size){timing=new long[size];}
        void add(int target,int literal,int decoded,long nanos){
            n++;if(decoded==target)correct++;if(literal!=target&&decoded==target)rescue++;
            if(literal==target&&decoded!=target)harm++;if(decoded!=literal)switched++;
            timing[index++]=nanos;
        }
        void print(String name){
            Arrays.sort(timing,0,index);
            System.out.printf(Locale.ROOT,"%s total=%d correct=%d accuracy=%.3f%% rescue=%d harm=%d switched=%d p50_us=%.2f p95_us=%.2f%n",
                name,n,correct,100.0*correct/n,rescue,harm,switched,timing[index/2]/1000.0,timing[(int)(index*.95)]/1000.0);
        }
    }
    public static void main(String[] args)throws Exception{
        Geometry[] g=geometry();
        HebrewTouchDecoder decoder=new HebrewTouchDecoder();
        decoder.setGeometry(g);
        Geometry t=key(g,'ת');
        require(decoder.decode('ת',t.x,t.y,"כתב",true,null)=='ת',"deliberate center tap");
        Geometry tsadi=key(g,'ץ');
        require(decoder.decode('ץ',t.x+.53f,t.y,"כתב",true,null)=='ת',"adjacent final-letter boundary");
        require(decoder.decode('ץ',tsadi.x,tsadi.y,"כתב",true,null)=='ץ',"intentional final letter");
        decoder.decode('ץ',t.x+.56f,t.y,"כתב",true,null);
        require((decoder.alternative(0)=='ת'||decoder.alternative(1)=='ת') &&
                (decoder.alternative(0)=='ץ'||decoder.alternative(1)=='ץ'),"ambiguous pair retained");
        require(decoder.decode('ת',t.x+.48f,t.y,"",true,null)=='ת',"empty prefix");
        require(decoder.decode('ת',t.x+.48f,t.y,"aב",true,null)=='ת',"mixed prefix");
        require(decoder.decode('ת',Float.NaN,t.y,"כתב",true,null)=='ת',"invalid point");
        require(decoder.decode('ת',t.x+.48f,t.y,"ז",true,null)=='ת',"short prefix");
        for(Geometry k:g) require(decoder.decode(k.code,k.x,k.y,"אבג",true,null)==k.code,"all deliberate centers");
        decoder.observeConfirmed('ת',t.x+.8f,t.y);
        decoder.clearLearning();
        require(decoder.decode('ת',t.x,t.y,"אבג",true,null)=='ת',"reset");
        System.out.println("PASS safety cases (all 27 letter centers, short/mixed/invalid input, reset)");
        if(args.length==0)return;
        List<String> lines=Files.readAllLines(Path.of(args[0]));
        Random random=new Random(290127);
        // Three independent profiles, no personal data. Adapt ONLY on separate
        // labeled synthetic calibration touches, never evaluation targets.
        for(float shift:new float[]{0,-.18f,.18f}) {
            decoder.setGeometry(g);
            HebrewTouchDecoder unadapted=new HebrewTouchDecoder();unadapted.setGeometry(g);
            for(int i=0;i<500;i++){
                Geometry k=g[random.nextInt(g.length)];
                decoder.observeConfirmed(k.code,k.x+shift+(float)random.nextGaussian()*.20f,
                    k.y+(float)random.nextGaussian()*.20f);
            }
            String profileId=HebrewTouchDecoder.profileId(g,1);
            HebrewTouchProfiles saved=new HebrewTouchProfiles(); saved.save(profileId,decoder);
            HebrewTouchProfiles reopened=new HebrewTouchProfiles(); reopened.loadDisk(saved.diskRecord());
            HebrewTouchDecoder persisted=new HebrewTouchDecoder(); persisted.setGeometry(g);
            require(reopened.restore(profileId,persisted),"restored quantized calibration");
            Stats[] stats=new Stats[8];
            for(int i=0;i<stats.length;i++) stats[i]=new Stats(lines.size());
            // JIT warm-up; timing excludes this.
            for(int i=0;i<3000;i++)decoder.decode('ת',t.x+.45f,t.y,"אבג",true,null);
            for(String line:lines){
                String[] parts=line.split("\t");int target=parts[1].charAt(0);Geometry k=key(g,target);
                boolean fast=random.nextBoolean();float sigma=fast?.29f:.19f;
                float x=k.x+shift+(float)random.nextGaussian()*sigma,y=k.y+(float)random.nextGaussian()*sigma;
                int literal=literal(g,x,y);
                stats[0].add(target,literal,literal,0);
                long z=System.nanoTime();int d=decoder.decodeForBenchmark(literal,x,y,parts[0],fast,null,false,false);
                stats[1].add(target,literal,d,System.nanoTime()-z);
                z=System.nanoTime();d=decoder.decodeForBenchmark(literal,x,y,parts[0],fast,null,true,false);
                stats[2].add(target,literal,d,System.nanoTime()-z);
                z=System.nanoTime();d=unadapted.decodeForBenchmark(literal,x,y,parts[0],fast,null,true,true);
                stats[3].add(target,literal,d,System.nanoTime()-z);
                z=System.nanoTime();d=decoder.decodeForBenchmark(literal,x,y,parts[0],fast,null,true,true);
                stats[4].add(target,literal,d,System.nanoTime()-z);
                z=System.nanoTime();d=decoder.decode(literal,x,y,parts[0],fast,null);
                stats[5].add(target,literal,d,System.nanoTime()-z);
                z=System.nanoTime();d=unadapted.decode(literal,x,y,parts[0],fast,null);
                stats[6].add(target,literal,d,System.nanoTime()-z);
                z=System.nanoTime();d=persisted.decode(literal,x,y,parts[0],fast,null);
                stats[7].add(target,literal,d,System.nanoTime()-z);
            }
            System.out.println("profile_shift="+shift);
            String[] names={"hitbox-proxy","adaptive-gaussian","adaptive-neural-spatial","hybrid-unadapted","hybrid-adapted","gaussian-plus-neural-lm","gaussian-lm-cold","gaussian-lm-restored"};
            for(int i=0;i<names.length;i++)stats[i].print(names[i]);
        }
    }
}
