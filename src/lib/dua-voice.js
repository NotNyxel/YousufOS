// The dua after the Adhan, read aloud. Voices:
//  - "kareem" / "kareem-slow": recordings made for YousufOS with Piper's
//    open Arabic voice (public/dua), so they work offline on every device;
//  - "device:<id>": one of the device's own Arabic voices (Android TV's
//    text-to-speech, or the voices Windows / Linux offer the browser);
//  - "off": the dua is shown without a voice.
import { android, isAndroid, listen, playableUrl } from "./platform";

export const DUA_AFTER_ADHAN = {
  // Sahih al-Bukhari 614 (without the later addition "innaka la tukhlifu al-mi'ad").
  ar: "اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ، وَالصَّلَاةِ الْقَائِمَةِ، آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ، وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ",
  source: "Sahih al-Bukhari 614",
};

export const BUILTIN_VOICES = [
  { id: "kareem", label: "Kareem (built-in)", file: "/dua/after-adhan-kareem.mp3" },
  { id: "kareem-slow", label: "Kareem, slower (built-in)", file: "/dua/after-adhan-kareem-slow.mp3" },
];

function browserArabicVoices() {
  if (typeof speechSynthesis === "undefined") return Promise.resolve([]);
  const pick = () => speechSynthesis.getVoices().filter((v) => /^ar\b|^ar-/i.test(v.lang));
  const now = pick();
  if (now.length) return Promise.resolve(now);
  // Voices load asynchronously in some browsers.
  return new Promise((resolve) => {
    const done = () => resolve(pick());
    speechSynthesis.addEventListener?.("voiceschanged", done, { once: true });
    setTimeout(done, 1500);
  });
}

/** The device's own Arabic voices: [{id: "device:<id>", label}]. */
export async function deviceVoices() {
  if (isAndroid()) {
    const a = android();
    if (!a.ttsVoices) return [];
    return new Promise((resolve) => {
      let off = () => {};
      const timer = setTimeout(() => {
        off();
        resolve([]);
      }, 6000);
      listen("tts-voices", (list) => {
        clearTimeout(timer);
        off();
        resolve((Array.isArray(list) ? list : []).map((v) => ({ id: `device:${v.id}`, label: v.name })));
      }).then((f) => {
        off = f;
        a.ttsVoices();
      });
    });
  }
  const voices = await browserArabicVoices();
  return voices.map((v) => ({ id: `device:${v.voiceURI || v.name}`, label: `${v.name}${v.localService === false ? " (online)" : ""}` }));
}

/**
 * Reads the dua with a voice. Returns { done: Promise, stop() }; done
 * resolves when it has finished (or couldn't play).
 */
export function speakDua(voice, volume = 0.8) {
  const text = DUA_AFTER_ADHAN.ar;
  let stop = () => {};
  const done = new Promise((resolve) => {
    if (!voice || voice === "off") return resolve();
    if (voice.startsWith("device:")) {
      const id = voice.slice(7);
      if (isAndroid()) {
        const a = android();
        if (!a.ttsSpeak) return resolve();
        const utt = `dua-${Date.now()}`;
        let off = () => {};
        const finish = () => {
          clearTimeout(guard);
          off();
          resolve();
        };
        const guard = setTimeout(finish, 45000);
        listen("tts-done", (e) => e?.id === utt && finish()).then((f) => {
          off = f;
          a.ttsSpeak(text, id, 0.85, utt);
        });
        stop = () => {
          a.ttsStop?.();
          finish();
        };
        return;
      }
      if (typeof speechSynthesis === "undefined") return resolve();
      browserArabicVoices().then((voices) => {
        const u = new SpeechSynthesisUtterance(text);
        u.lang = "ar";
        u.rate = 0.85;
        u.volume = volume;
        const v = voices.find((x) => (x.voiceURI || x.name) === id);
        if (v) u.voice = v;
        u.onend = () => resolve();
        u.onerror = () => resolve();
        speechSynthesis.cancel();
        speechSynthesis.speak(u);
        stop = () => {
          speechSynthesis.cancel();
          resolve();
        };
      });
      return;
    }
    const builtin = BUILTIN_VOICES.find((v) => v.id === voice) || BUILTIN_VOICES[0];
    const audio = new Audio();
    audio.dataset.adhan = "1";
    audio.volume = volume;
    audio.onended = () => resolve();
    audio.onerror = () => resolve();
    stop = () => {
      audio.pause();
      resolve();
    };
    playableUrl(builtin.file)
      .then((src) => {
        audio.src = src;
        return audio.play();
      })
      .catch(() => resolve());
  });
  return { done, stop: () => stop() };
}
