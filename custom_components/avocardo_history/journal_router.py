"""Protocol topic routing, called by the single History writer, not MQTT directly."""
import json
import re
from .journal_receiver import ID, RECORD, Refused, require, unique_pairs

TOPIC=re.compile(r"avocardo/((?:ac|mb)_[0-9a-f]{16})/history/v1/(hello|[0-9a-f]{32}/record)")

def process(receiver, topic, payload, retained, approved, selected, now_ms):
    require(not retained and isinstance(topic,str),"retained or invalid message")
    match=TOPIC.fullmatch(topic)
    require(match is not None,"unrecognized journal topic")
    device,action=match.groups()
    require(device in approved and approved[device] in selected,"unapproved device")
    base=f"avocardo/{device}/history/v1"
    if action=="hello":
        require(isinstance(payload,bytes) and len(payload)<=512,"invalid hello size")
        try:
            o=json.loads(payload.decode("utf-8"),object_pairs_hook=unique_pairs)
        except (ValueError,UnicodeError,RecursionError) as exc:
            raise Refused("invalid hello JSON") from exc
        require(isinstance(o,dict) and set(o)=={"v","nonce"} and type(o["v"]) is int and o["v"]==1,"invalid hello fields")
        result=receiver.hello(device,o["nonce"],approved,selected,now_ms)
        response=f"{base}/welcome"
    else:
        token=action.split("/")[0]
        result=receiver.accept(device,payload,selected,now_ms,enrollment=token,approved=approved)
        response=f"{base}/{token}/ack"
    return response,json.dumps(result,separators=(",",":")).encode("utf-8")
