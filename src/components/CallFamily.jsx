import { useEffect, useRef, useState } from "react";
import { Check, LoaderCircle, PhoneCall, TriangleAlert } from "lucide-react";
import Sheet from "./Sheet";
import { PROBLEMS, callFamily, canCall, wasSeen } from "../lib/help";
import { useI18n } from "../lib/settings-store";

const WAIT = 20 * 60000; // how long it keeps looking for an answer

// "Call me" or "something's not working": tells the family's phones, and
// says when someone saw it (ntfy). where: what was on screen.
export default function CallFamily({ settings, where, onClose }) {
  const { t } = useI18n();
  const ready = canCall(settings);
  const [step, setStep] = useState("ask"); // ask | what | sending | sent | told | seen | failed
  const [problem, setProblem] = useState("");
  const since = useRef(0);
  const send = async (what) => {
    setProblem(what);
    setStep("sending");
    since.current = Math.floor(Date.now() / 1000) - 2;
    const r = await callFamily(settings, what, where, t);
    setStep(!r.sent ? "failed" : r.answers ? "sent" : "told");
  };
  const { notify } = settings;
  useEffect(() => {
    if (step !== "sent") return;
    let alive = true;
    const until = Date.now() + WAIT;
    const id = setInterval(async () => {
      if (Date.now() > until) return clearInterval(id);
      if ((await wasSeen(notify, since.current)) && alive) setStep("seen");
    }, 8000);
    return () => {
      alive = false;
      clearInterval(id);
    };
  }, [step, notify]);
  const LOOK = {
    ask: [PhoneCall, t("What do you need?"), ""],
    what: [TriangleAlert, t("What's wrong?"), ""],
    sending: [LoaderCircle, t("Sending…"), ""],
    sent: [Check, t("Message sent"), t("This will tell you when they see it.")],
    told: [Check, t("Message sent"), ""],
    seen: [Check, t("They saw your message"), ""],
    failed: [TriangleAlert, t("It couldn't be sent"), t("Check the internet connection, then try again.")],
  };
  const [Icon, title, hint] = ready ? LOOK[step] : [TriangleAlert, t("The call button isn't set up yet"), t("Settings → Phone & Remote → Call button")];
  const button = (label, act, main) => (
    <button key={label} data-nav data-nav-default={main || undefined} onClick={act} className={`focus-row rounded-[1.6rem] px-[2.8rem] py-[1.2rem] text-[2.1rem] font-bold ${main ? "bg-accent text-on-accent" : "bg-ink/10"}`}>{label}</button>
  );
  const buttons = !ready ? [button(t("Close"), onClose, true)]
    : step === "ask" ? [button(t("Call me"), () => send(""), true), button(t("Something's not working"), () => setStep("what"))]
    : step === "what" ? PROBLEMS.map((p, i) => button(t(p), () => send(p), i === 0))
    : step === "failed" ? [button(t("Try again"), () => send(problem), true), button(t("Close"), onClose)]
    : step === "sending" ? null
    : [button(t("OK"), onClose, true)];
  return (
    <Sheet key={`${ready}-${step}`} width="72rem" onClose={step === "what" ? () => setStep("ask") : onClose}>
      <div data-call className="flex flex-col items-center px-[2rem] py-[2rem] text-center">
        <Icon className={`h-[5.6rem] w-[5.6rem] ${step === "failed" || !ready ? "text-red-400" : step === "seen" ? "text-emerald-400" : "text-accent"} ${step === "sending" ? "animate-spin" : ""}`} strokeWidth={1.7} />
        <div className="mt-[1.4rem] text-[3.2rem] font-bold leading-tight">{title}</div>
        {hint && <div className="mt-[0.8rem] text-[1.8rem] text-ink-dim">{hint}</div>}
        <div className={`mt-[2.2rem] gap-[1.2rem] ${step === "what" && ready ? "grid w-full grid-cols-2" : "flex"}`}>{buttons}</div>
      </div>
    </Sheet>
  );
}
