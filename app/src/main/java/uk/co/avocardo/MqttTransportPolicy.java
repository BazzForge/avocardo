package uk.co.avocardo;

/** UI policy for explicit tests and saves; existing saved connections are not migrated. */
final class MqttTransportPolicy {
    private MqttTransportPolicy(){}
    static final String WARNING="MQTT itself is not encrypted. Credentials and playback data may be readable by others on the network. Use only a trusted private network or encrypted tunnel; never expose plain MQTT to the internet.";
    static final String ACKNOWLEDGEMENT="I understand and trust this network";
    static boolean isPlain(String address){return address!=null&&address.startsWith("tcp://")&&ConnectionChecks.validBroker(address);}
    static boolean mayTest(String address,boolean acknowledged){
        return address!=null&&ConnectionChecks.validBroker(address)&&(!isPlain(address)||acknowledged);
    }
    static boolean maySave(String address,boolean acknowledged){
        return address!=null&&(address.isEmpty()||mayTest(address,acknowledged));
    }
    static String description(String address){
        if(address==null||address.isEmpty())return "Broker not configured";
        if(!ConnectionChecks.validBroker(address))return "Enter a valid MQTT broker address";
        return isPlain(address)?"MQTT without TLS":"MQTT with TLS · certificate and hostname verification";
    }
}
