// Settings -> System on Android TV: choose what the remote's buttons do.
// Remotes send different codes for the same picture, so instead of guessing,
// "Set up a button" waits for a press and lets the person pick its function.
import { useEffect, useRef, useState } from "react";
import { Keyboard, RotateCcw, ShieldCheck } from "lucide-react";
import { ActionRow, OptionRow, SectionTitle } from "../components/controls";
import { android, isAndroid, listen } from "../lib/platform";
import { useI18n } from "../lib/settings-store";

const ACTIONS = [
  { value: "default", label: "Its usual function" },
  { value: "simple", label: "Simple mode on / off" },
  { value: "livetv", label: "Live TV" },
  { value: "apps", label: "Apps" },
  { value: "home", label: "Home" },
  { value: "search", label: "Search" },
  { value: "prayer", label: "Prayer" },
  { value: "quran", label: "Qur'an" },
  { value: "news", label: "News" },
  { value: "games", label: "Games" },
  { value: "cameras", label: "Cameras" },
  { value: "kids", label: "Kids profile" },
  { value: "sleep", label: "Sleep timer" },
  { value: "settings", label: "YousufOS settings" },
  { value: "tvsettings", label: "TV settings" },
  { value: "remove", label: "Forget this button" },
];

export default function RemoteButtons({ settings, update, action = "default" }) {
  const { t } = useI18n();
  const keys = settings.remote?.keys || {};
  const [state, setState] = useState("idle"); // idle | waiting | none
  const timer = useRef();
  const [everywhere, setEverywhere] = useState(() => isAndroid() && !!android().keyServiceOn?.());
  const [stuck, setStuck] = useState(false);
  const able = isAndroid() && typeof android().learnKey === "function";
  useEffect(() => {
    if (!able) return;
    const off = listen("remote-learn", (b) => {
      clearTimeout(timer.current);
      setState("idle");
      update("remote.keys", (m = {}) => ({ ...m, [b.id]: { name: b.name, action: action !== "default" ? action : m[b.id]?.action || "default" } }));
    });
    const no = listen("remote-learn-fixed", () => setState("fixed"));
    // Back from the TV's Accessibility page.
    const back = listen("android-resume", () => setEverywhere(!!android().keyServiceOn?.()));
    return () => {
      off.then((f) => f());
      back.then((f) => f());
      no.then((f) => f());
      clearTimeout(timer.current);
      android().learnKey(false);
    };
  }, [able, update, action]);
  if (!able) return null;
  const learn = () => {
    setState("waiting");
    android().learnKey(true);
    clearTimeout(timer.current);
    timer.current = setTimeout(() => {
      android().learnKey(false);
      setState("none");
    }, 10000);
  };
  return (
    <>
      <SectionTitle>Remote buttons</SectionTitle>
      <ActionRow
        label="Set up a button"
        Icon={Keyboard}
        hint={state === "waiting" ? t("Press the button on the remote now…") : state === "fixed" ? t("The arrows, OK, numbers and volume always keep their job. Press another button now…") : state === "none" ? t("Nothing arrived: the TV keeps that button for itself, so YousufOS can't change it.") : t("Press this, then the button on the remote, then choose what it opens")}
        onAction={learn}
      />
      <ActionRow
        label="Work in every app"
        Icon={ShieldCheck}
        hint={everywhere ? t("On: your buttons also work inside YouTube, Netflix and other apps") : stuck ? t("Turn on “YousufOS remote buttons” in the list that opened, then come back") : t("Off: press to turn it on. Needed for the Google Assistant button")}
        onAction={() => {
          if (everywhere) return;
          if (android().keyServiceEnable()) setTimeout(() => setEverywhere(!!android().keyServiceOn()), 1500);
          else {
            setStuck(true);
            android().openSettings("accessibility");
          }
        }}
      />
      {Object.entries(keys).filter(([, k]) => action === "default" || k.action === action || k.action === "remove").map(([id, k]) => (
        <OptionRow key={id} label={t("Button: {name}", { name: k.name })} value={k.action} options={ACTIONS}
          hint={k.action === "remove" ? t("Forgotten when you leave Settings") : undefined}
          onChange={(v) => update("remote.keys", (m = {}) => ({ ...m, [id]: { ...m[id], action: v } }))} />
      ))}
      <ActionRow label="Reset all buttons" Icon={RotateCcw} confirm hint={t("Every button back to normal. From anywhere in YousufOS: hold Back for 8 seconds")} onAction={() => update("remote.keys", () => ({}))} />
    </>
  );
}
