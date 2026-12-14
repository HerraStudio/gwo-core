package com.sgr792.gwo.client.render.context;

import java.util.IdentityHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiPredicate;

/** Bounded render-thread cache of immutable model/rule matches, never dynamic visibility. */
final class BoneRuleMatchCache {
    private final Map<Object,Map<Key,Boolean>> models = new IdentityHashMap<>();
    private record Key(String rules,String bone) {}
    boolean matches(Object model,String rules,String bone,BiPredicate<String,String> match) {
        if(rules==null||rules.isBlank()||bone==null||bone.isBlank())return false;
        var values=models.get(model);
        if(values==null){
            if(models.size()>=32)models.clear();
            values=new HashMap<>();models.put(model,values);
        }
        var key=new Key(rules,bone);Boolean cached=values.get(key);
        if(cached!=null)return cached;
        boolean result=false;
        for(String rule:rules.split("[,;\\s]+")) {
            if(!rule.isBlank()&&match.test(bone,rule)){result=true;break;}
        }
        if(values.size()>=4096)values.clear();
        values.put(key,result);return result;
    }
}
