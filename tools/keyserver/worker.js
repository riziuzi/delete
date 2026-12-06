// Utho voice key server (Cloudflare Worker). Off until accounts are added.
//
// Keeps the Gemini and Sarvam keys out of the app: the app sends a short WAV clip with its own token,
// the Worker adds the key, calls the service and returns {"text": "...", "ms": n}.
//
// Set these with `wrangler secret put <NAME>`:
//   APP_TOKEN       any long random string; type the same one in the app (Testing & diagnostics > Voice engines)
//   GEMINI_API_KEY  from Google AI Studio
//   SARVAM_API_KEY  from dashboard.sarvam.ai
// Optional plain vars (wrangler.toml [vars]):
//   GEMINI_MODEL    default "gemini-2.5-flash"
//   SARVAM_MODEL    default "saaras:v3"
//   SARVAM_MODE     default "codemix" (Hindi words in Devanagari, English words in English)

const json = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json" } });

function base64(buf) {
  let s = "";
  const b = new Uint8Array(buf);
  for (let i = 0; i < b.length; i += 0x8000) s += String.fromCharCode.apply(null, b.subarray(i, i + 0x8000));
  return btoa(s);
}

async function gemini(env, wav, lang) {
  const model = env.GEMINI_MODEL || "gemini-2.5-flash";
  const prompt =
    "Transcribe this short note from an Indian student about what they studied. " +
    "They speak Hindi, English or both mixed. Write it exactly as said, in Roman script (Hinglish) for Hindi words. " +
    "Return only the transcript.";
  const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${env.GEMINI_API_KEY}`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ contents: [{ parts: [{ text: prompt }, { inline_data: { mime_type: "audio/wav", data: base64(wav) } }] }] }),
  });
  const o = await r.json();
  if (!r.ok) throw new Error(o.error?.message || `Gemini ${r.status}`);
  return (o.candidates?.[0]?.content?.parts || []).map((p) => p.text || "").join("").trim();
}

async function sarvam(env, wav, lang) {
  const form = new FormData();
  form.append("file", new Blob([wav], { type: "audio/wav" }), "clip.wav");
  form.append("model", env.SARVAM_MODEL || "saaras:v3");
  form.append("mode", env.SARVAM_MODE || "codemix");
  form.append("language_code", lang || "hi-IN");
  const r = await fetch("https://api.sarvam.ai/speech-to-text", {
    method: "POST",
    headers: { "api-subscription-key": env.SARVAM_API_KEY },
    body: form,
  });
  const o = await r.json();
  if (!r.ok) throw new Error(o.error?.message || o.message || `Sarvam ${r.status}`);
  return (o.transcript || "").trim();
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    if (req.method !== "POST") return json({ ok: true, engines: ["gemini", "sarvam"] });
    if (!env.APP_TOKEN || req.headers.get("x-utho-token") !== env.APP_TOKEN) return json({ error: "Wrong token" }, 401);
    const wav = await req.arrayBuffer();
    if (wav.byteLength > 2_000_000) return json({ error: "Clip too long" }, 413);
    const lang = url.searchParams.get("lang") || "hi-IN";
    const t0 = Date.now();
    try {
      if (url.pathname === "/gemini") return json({ text: await gemini(env, wav, lang), ms: Date.now() - t0 });
      if (url.pathname === "/sarvam") return json({ text: await sarvam(env, wav, lang), ms: Date.now() - t0 });
      return json({ error: "Unknown engine" }, 404);
    } catch (e) {
      return json({ error: String(e.message || e) }, 502);
    }
  },
};
