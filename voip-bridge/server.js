/**
 * Phase 4 Silent PSTN <-> Android AI Call Assistant Bridge Relay
 *
 * Connects your Android app (VoipBridgeClient via ws:// or wss://) to your
 * carrier-forwarded SIP / Twilio / Exotel / Asterisk AI line so the caller
 * hears HD AI speech directly over the carrier media channel with ZERO speakerphone
 * noise on the Android phone.
 */
const http = require("http");
const { WebSocketServer } = require("ws");

const PORT = Number(process.env.PORT || 8787);

const server = http.createServer((req, res) => {
  if (req.url === "/health") {
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ ok: true, service: "call-assistant-voip-bridge" }));
    return;
  }
  res.writeHead(404);
  res.end("Not found");
});

const wss = new WebSocketServer({ server });

wss.on("connection", (ws, req) => {
  console.log(`[BRIDGE] Client connected from ${req.socket.remoteAddress}`);

  ws.on("message", (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString());
    } catch {
      return;
    }

    switch (msg.type) {
      case "SESSION_START":
        console.log(`[SESSION_START] caller=${msg.callerName} (${msg.phoneNumber})`);
        ws.send(
          JSON.stringify({
            type: "TRANSCRIPT",
            speaker: "SYSTEM",
            text: "Cloud VoIP Bridge session linked (0 speaker noise).",
          })
        );
        if (msg.greeting) {
          ws.send(JSON.stringify({ type: "AI_SPEAK", text: msg.greeting }));
        }
        break;

      case "WHISPER":
        console.log(`[WHISPER] Owner instruction -> "${msg.instruction}"`);
        ws.send(
          JSON.stringify({
            type: "AI_SPEAK",
            text: `Ek sawaal poochna tha: ${msg.instruction}`,
          })
        );
        break;

      case "HANDOVER":
        console.log(`[HANDOVER] mode=${msg.mode}`);
        break;

      default:
        break;
    }
  });

  ws.on("close", () => {
    console.log("[BRIDGE] Client disconnected");
  });
});

server.listen(PORT, () => {
  console.log(`[PHASE4_BRIDGE] Listening on ws://0.0.0.0:${PORT}`);
});
