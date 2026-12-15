package uk.co.avocardo;
final class SetupFlow {
    static final int WELCOME=0,ACCESS=1,APPS=2,HISTORY=3,MQTT=4,FINISH=5;
    private SetupFlow(){}
    static int afterHistory(boolean homeAssistant){return homeAssistant?MQTT:FINISH;}
    static int total(boolean homeAssistant){return homeAssistant?6:5;}
    static int position(int step,boolean homeAssistant){return step==FINISH?total(homeAssistant):step+1;}
    static int previous(int step,boolean homeAssistant){
        if(step==FINISH&&!homeAssistant)return HISTORY;
        return Math.max(WELCOME,step-1);
    }
    static boolean defaultHousehold(boolean mqttEnabled){return mqttEnabled;}
}
