// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.touch;

import java.util.LinkedHashMap;
import java.util.Map;

/** Small, bounded in-memory aggregate cache; independent of Android storage. */
public final class HebrewTouchProfiles {
    private static final int LIMIT=6;
    private final LinkedHashMap<String,String> memory=new LinkedHashMap<>(8,.75f,true);
    private final LinkedHashMap<String,String> disk=new LinkedHashMap<>(8,.75f,true);

    public void clear() { memory.clear(); disk.clear(); }

    private static boolean validKey(String id) {
        return id != null && id.matches("[0-9a-f]{1,16}");
    }

    private void trim() {
        while(memory.size()>LIMIT) {
            String oldest=memory.keySet().iterator().next();
            memory.remove(oldest); disk.remove(oldest);
        }
        while(disk.size()>LIMIT) disk.remove(disk.keySet().iterator().next());
    }

    public boolean restore(String key, HebrewTouchDecoder decoder) {
        if (!validKey(key)) return false;
        disk.get(key);
        return decoder.restoreAggregate(memory.get(key));
    }

    public boolean save(String key, HebrewTouchDecoder decoder) {
        if(!validKey(key)) return false;
        String old = diskRecord();
        memory.put(key,decoder.exportAggregate(false));
        String record=decoder.exportAggregate(true);
        if(record!=null) disk.put(key,record);
        trim();
        return !diskRecord().equals(old);
    }

    public String diskRecord() {
        StringBuilder out=new StringBuilder(3000);
        for(Map.Entry<String,String> e:disk.entrySet())
            out.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        return out.toString();
    }

    public void loadDisk(String value) {
        clear();
        if(value==null || value.length()>12000) return;
        // Validate and re-quantize all records; reject the file on corruption,
        // process only six records and never trust persisted counts.
        HebrewTouchDecoder validator=new HebrewTouchDecoder();
        int entries=0;
        for(String row:value.split("\n")){
            if(row.isEmpty())continue;
            int split=row.indexOf('=');
            if(++entries>LIMIT || split<1){clear();return;}
            String key=row.substring(0,split), data=row.substring(split+1);
            if(!validKey(key) || disk.containsKey(key) || !validator.restoreAggregate(data)){
                clear();return;
            }
            String clean=validator.exportAggregate(true);
            if(clean==null){clear();return;}
            memory.put(key,clean);disk.put(key,clean);
        }
    }
}
