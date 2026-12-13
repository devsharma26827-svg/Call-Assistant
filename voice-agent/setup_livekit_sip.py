"""
Provision LiveKit Cloud Inbound SIP Trunk and Dispatch Rule for silent caller handling,
and print the LiveKit SIP Host + setup requirements without leaking secrets.
"""
import argparse
import asyncio
import os
import secrets
from urllib.parse import urlparse
from dotenv import load_dotenv
from livekit import api
from livekit.protocol import sip as sip_proto

load_dotenv(override=True)


def derive_sip_host(livekit_url: str) -> str:
    host = urlparse(livekit_url).hostname or ""
    if host.endswith(".livekit.cloud"):
        sub = host[: -len(".livekit.cloud")]
        return f"{sub}.sip.livekit.cloud"
    return host


async def ensure_livekit_sip(inbound_number: str = "", auth_user: str = "", auth_pass: str = "") -> None:
    livekit_url = os.getenv("LIVEKIT_URL", "").strip()
    if not livekit_url:
        raise RuntimeError("LIVEKIT_URL missing in .env")

    sip_host = derive_sip_host(livekit_url)
    print(f"LIVEKIT_SIP_HOST: {sip_host}")

    lk = api.LiveKitAPI()
    try:
        trunks = (await lk.sip.list_inbound_trunk(api.ListSIPInboundTrunkRequest())).items
        trunk_id = trunks[0].sip_trunk_id if trunks else None
        if not trunk_id:
            if not inbound_number and not (auth_user and auth_pass):
                auth_user = os.getenv("SIP_AUTH_USER", "").strip() or "callassistant_sip"
                auth_pass = os.getenv("SIP_AUTH_PASSWORD", "").strip() or secrets.token_urlsafe(18)

            info_kwargs = dict(name="CallAssistant-India-Inbound", krisp_enabled=True)
            if inbound_number:
                info_kwargs["numbers"] = [inbound_number]
            if auth_user and auth_pass:
                info_kwargs["auth_username"] = auth_user
                info_kwargs["auth_password"] = auth_pass

            created = await lk.sip.create_inbound_trunk(
                api.CreateSIPInboundTrunkRequest(trunk=sip_proto.SIPInboundTrunkInfo(**info_kwargs))
            )
            trunk_id = created.sip_trunk_id
            print(f"Created Inbound Trunk: {trunk_id} (auth_user={auth_user or 'number-locked'})")
        else:
            print(f"Existing Inbound Trunk: {trunk_id} ({trunks[0].name})")

        rules = (await lk.sip.list_dispatch_rule(api.ListSIPDispatchRuleRequest())).items
        if not rules:
            rule = await lk.sip.create_dispatch_rule(
                api.CreateSIPDispatchRuleRequest(
                    name="CallAssistant-AI-Route",
                    trunk_ids=[trunk_id],
                    rule=sip_proto.SIPDispatchRule(
                        dispatch_rule_individual=sip_proto.SIPDispatchRuleIndividual(
                            room_prefix="call-"
                        )
                    ),
                )
            )
            print(f"Created Dispatch Rule: {rule.sip_dispatch_rule_id} (room_prefix=call-)")
        else:
            print(f"Existing Dispatch Rule: {rules[0].sip_dispatch_rule_id}")
    finally:
        await lk.aclose()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--number", default=os.getenv("SIP_TRUNK_NUMBER", "").strip())
    args = parser.parse_args()
    asyncio.run(ensure_livekit_sip(inbound_number=args.number))
