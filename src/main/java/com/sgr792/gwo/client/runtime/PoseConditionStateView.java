package com.sgr792.gwo.client.runtime;
import com.sgr792.gwo.client.animation.GunAnimationHandler;
import com.sgr792.gwo.client.animation.GunStateViewer;
import com.sgr792.gwo.content.GunDefinition;
import net.minecraft.world.item.ItemStack;
import java.util.Map;

/** Immutable input view shared by the allocating oracle and compiled production coordinator. */
public interface PoseConditionStateView {
    Map<String,String> gunStates();
    String fireModeState();
    static PoseConditionStateView from(ItemStack stack,GunDefinition definition){
        RuntimePoseGraph.conditionViewBuilt();
        if(stack==null||stack.isEmpty()||definition==null)return of(Map.of(),"");
        Map<String,String> states=GunStateViewer.view(stack,definition).asMap();
        String fire=switch(ClientFireModePrediction.mode(stack)){
            case SEMI->GunAnimationHandler.FIREMODE_SEMI_STATIC;case BURST->GunAnimationHandler.FIREMODE_BURST_STATIC;
            case AUTO->GunAnimationHandler.FIREMODE_AUTO_STATIC;case CHARGE->GunAnimationHandler.FIREMODE_CHARGE_STATIC;};
        return of(states,fire);
    }
    static PoseConditionStateView of(Map<String,String> states,String fireMode){
        RuntimePoseGraph.conditionViewBuilt();
        Map<String,String> safe=states==null?Map.of():PoseStateMap.snapshot(states);String fire=fireMode==null?"":fireMode;
        return new PoseConditionStateView(){public Map<String,String> gunStates(){return safe;}
            public String fireModeState(){return fire;}};
    }
}
