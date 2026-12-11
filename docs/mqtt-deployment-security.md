# MQTT deployment security — private release review

AvoCARDo uses existing MQTT connections, not a separate application account. Home Assistant History requests return household statistics, not just the requesting device's viewing data. Anyone authorized to query History must therefore be trusted with household statistics. Device IDs and request nonces are routing identifiers, not authentication secrets.

## Mandatory authorization boundary

Use distinct authenticated broker principals for Home Assistant and each Android device. Disable anonymous access. Enforce broker ACLs; do not rely on MQTT client IDs as credentials. For untrusted networks require TLS with certificate and hostname verification. Never expose an unauthenticated broker to the internet.

The History query callback cannot determine the authenticated publishing principal. A broker with shared credentials or broad wildcard access does not provide device isolation. Where isolation cannot be enforced, do not enable household MQTT History access. Offline journal enrollment is a separate control and does not authorize household queries.

## Mosquitto example: History namespace only

Illustrative IDs below are fictional. Merge these narrow rules into a reviewed complete broker policy for the actual deployment. This is not a complete ACL for Android discovery, live playback, artwork or Home Assistant operation. Existing broader grants can defeat isolation; inspect all effective ACLs and plugins before deployment.

```
user ha_history
topic read avocardo/+/history/query/+
topic write avocardo/+/history/result/+
topic read avocardo/+/history/v1/hello
topic read avocardo/+/history/v1/+/record
topic write avocardo/+/history/v1/welcome
topic write avocardo/+/history/v1/+/ack

user device_a
topic write avocardo/ac_0000000000000001/history/query/+
topic read avocardo/ac_0000000000000001/history/result/+
topic write avocardo/ac_0000000000000001/history/v1/hello
topic write avocardo/ac_0000000000000001/history/v1/+/record
topic read avocardo/ac_0000000000000001/history/v1/welcome
topic read avocardo/ac_0000000000000001/history/v1/+/ack
```

Repeat device rules with the actual device-specific principal and ID. The HA principal is the principal used by the HA MQTT integration, not necessarily a separate HA service. Scope every additional live-state/discovery permission to the actual implementation. Never grant a device unrestricted avocardo/# or # access. A broker's default allow policy or additional grants must not bypass these rules.

## Deployment acceptance

Using synthetic data and two device principals, verify authorized query and response, denial of cross-device query and read access, denial of forged responses and journal acknowledgements, and authorized operation after denied operations. Verify actual unauthorized message delivery, not only a publisher exit code. Verify TLS separately if required. Confirm that any device given query rights is trusted with household data. Check retained MQTT data, HA Recorder, backups, diagnostics and title storage separately.

Six isolated Mosquitto query ACL checks passed in the private review. The above complete deployment policy, journal permissions, additional playback/discovery grants and TLS are not established by those six checks. Review actual broker support before enabling History. No production settings have been changed.

## Privacy

History title capture is optional and off by default. Turning it off is not a promise to purge unrelated retained messages, Recorder rows or backups. Use supported deletion and retention controls. Do not publish real histories, credentials or broker addresses in support requests.

Private review only. Publication and final provider/notice clearance remain separate gates.
