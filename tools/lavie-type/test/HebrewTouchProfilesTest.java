// SPDX-License-Identifier: GPL-3.0-only
import helium314.keyboard.latin.touch.HebrewTouchDecoder;
import helium314.keyboard.latin.touch.HebrewTouchDecoder.Geometry;
import helium314.keyboard.latin.touch.HebrewTouchProfiles;

/** Portable profile privacy/retention regression checks with invented observations. */
public final class HebrewTouchProfilesTest {
    private static int tests;
    static void check(boolean value,String description){
        tests++;if(!value)throw new AssertionError(description);
    }
    public static void main(String[] args){
        Geometry[] geo={new Geometry('ת',0,0,1,1),new Geometry('ץ',1,0,1,1)};
        HebrewTouchDecoder d=new HebrewTouchDecoder();d.setGeometry(geo);
        HebrewTouchProfiles p=new HebrewTouchProfiles();
        String id=HebrewTouchDecoder.profileId(geo,1);
        check(!id.equals(HebrewTouchDecoder.profileId(geo,2)),"distinct posture");
        check(!id.equals(HebrewTouchDecoder.profileId(new Geometry[]{new Geometry('ת',0,0,2,1)},1)),"distinct geometry");
        for(int i=0;i<11;i++)d.observeConfirmed('ת',.18f,.03f);
        check(d.exportAggregate(true)==null,"not enough explicit confirmations");
        check(!p.save(id,d)&&p.diskRecord().isEmpty(),"unpersisted low count");
        d.clearLearning();
        check(p.restore(id,d),"low count remembers in process");
        d.observeConfirmed('ץ',1.15f,0);
        check(p.save(id,d),"threshold reached");
        String saved=d.exportAggregate(true);
        check(saved!=null,"threshold snapshot");
        String[] rows=saved.split(";");
        check(rows[2+'ץ'-'א'].equals("0,0,0"),"one key sample not persisted");
        check(!p.diskRecord().contains("ת")&&!p.diskRecord().contains("ץ"),"no literal keys or words");
        d.clearLearning();
        HebrewTouchProfiles restored=new HebrewTouchProfiles();
        restored.loadDisk(p.diskRecord());
        check(restored.restore(id,d),"restored after process reload");
        check(saved.equals(d.exportAggregate(true)),"quantized aggregate round trip");
        for(int i=0;i<20;i++){
            d.observeConfirmed('ת',20f,0);
            d.observeConfirmed('ת',Float.NaN,0);
        }
        check(saved.equals(d.exportAggregate(true)),"outliers and invalid points ignored");
        check(!d.restoreAggregate("1;100,9999,9999"),"corrupt record rejected");
        check(d.exportAggregate(true)==null,"corrupt state resets");
        restored.loadDisk("untrusted=1;0,0,0");
        check(restored.diskRecord().isEmpty(),"malformed storage fails closed");
        for(int i=0;i<7;i++){
            d.clearLearning();
            for(int j=0;j<12;j++)d.observeConfirmed('ת',.1f,0);
            restored.save(Integer.toHexString(i),d);
        }
        check(restored.diskRecord().split("\n").length==6,"max profiles");
        check(!restored.restore("0",d),"oldest evicted");
        restored.clear();
        check(restored.diskRecord().isEmpty()&&!restored.restore("6",d),"reset deletes profile and memory");
        System.out.println("PASS: "+tests+" profile isolation, threshold, bounds, corruption, eviction and reset cases");
    }
}
