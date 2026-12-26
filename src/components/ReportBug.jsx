import { useEffect, useRef, useState } from "react";
import { Bug, Check, LoaderCircle, TriangleAlert, Video, VideoOff } from "lucide-react";
import Sheet from "./Sheet";
import TextEntry from "./TextEntry";
import { PROBLEMS, canReport, dropClip, sendReport } from "../lib/help";
import { useI18n } from "../lib/settings-store";

// "Report a bug": what's wrong, with the last 30 seconds of the screen.
// before: what was set aside when it opened (freezeClip); where: what was on
// screen; onSent: starts waiting for an answer, which comes back as
// answer: {text}.
export default function ReportBug({ settings, where, before, answer, onSent, onClose }) {
  const { t, lang } = useI18n();
  const ready = canReport(settings);
  const seconds = before?.seconds || 0;
  const [at, setStep] = useState("what"); // what | write | sending | sent | told | kept | failed
  const [clip, setClip] = useState(true);
  const [problem, setProblem] = useState("");
  const step = at === "sent" && answer ? "seen" : at;
  useEffect(() => () => dropClip(), []);
  const alive = useRef(true);
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);
  const send = async (what) => {
    setProblem(what);
    setStep("sending");
    const r = await sendReport(settings, { problem: what, where, before, clip: clip && seconds > 0 }, t);
    if (r.dm || r.ntfy) onSent(r);
    if (alive.current) setStep(r.sent ? (r.dm || r.ntfy ? "sent" : "told") : r.saved ? "kept" : "failed");
  };
  if (step === "write")
    return <TextEntry title={t("What happened?")} value={PROBLEMS.includes(problem) ? "" : problem} layout="text" arabic={lang === "ar"} saveLabel={t("Send")} onClose={() => setStep("what")} onSave={(v) => v.trim() && send(v.trim().slice(0, 300))} />;
  const LOOK = {
    what: [Bug, t("What's wrong?"), ""],
    sending: [LoaderCircle, t("Sending…"), clip && seconds > 0 ? t("The clip takes a few seconds.") : ""],
    sent: [Check, t("Report sent"), t("This will tell you when someone answers.")],
    told: [Check, t("Report sent"), ""],
    kept: [Check, t("Report saved"), t("It couldn't be sent, but it's on the phone panel: More → Bug reports.")],
    seen: [Check, answer?.text ? `“${answer.text}”` : t("They saw your report"), answer?.text ? t("They wrote back") : ""],
    failed: [TriangleAlert, t("It couldn't be sent"), t("Check the internet connection, then try again.")],
  };
  const [Icon, title, hint] = ready ? LOOK[step] : [TriangleAlert, t("Bug reports aren't set up yet"), t("Settings → Phone & Remote → Bug reports")];
  const button = (label, act, main) => (
    <button key={label} data-nav data-nav-default={main || undefined} onClick={act} className={`focus-row rounded-[1.6rem] px-[2.8rem] py-[1.2rem] text-[2.1rem] font-bold ${main ? "bg-accent text-on-accent" : "bg-ink/10"}`}>{label}</button>
  );
  const buttons = !ready ? [button(t("Close"), onClose, true)]
    : step === "what" ? [...PROBLEMS.map((p, i) => button(t(p), () => send(p), i === 0)), button(t("Write it"), () => setStep("write"))]
    : step === "failed" ? [button(t("Try again"), () => send(problem), true), button(t("Close"), onClose)]
    : step === "sending" ? null
    : [button(t("OK"), onClose, true)];
  const asking = step === "what" && ready;
  const Clip = clip ? Video : VideoOff;
  return (
    <Sheet key={`${ready}-${step}`} width="72rem" onClose={onClose}>
      <div data-report className="flex flex-col items-center px-[2rem] py-[2rem] text-center">
        <Icon className={`h-[5.6rem] w-[5.6rem] ${step === "failed" || !ready ? "text-red-400" : step === "seen" ? "text-emerald-400" : "text-accent"} ${step === "sending" ? "animate-spin" : ""}`} strokeWidth={1.7} />
        <div dir="auto" className="mt-[1.4rem] text-[3.2rem] font-bold leading-tight">{title}</div>
        {hint && <div className="mt-[0.8rem] text-[1.8rem] text-ink-dim">{hint}</div>}
        <div className={`mt-[2.2rem] gap-[1.2rem] ${asking ? "grid w-full grid-cols-2" : "flex"}`}>{buttons}</div>
        {asking && seconds > 0 && (
          <button data-nav aria-pressed={clip} onClick={() => setClip(!clip)} className="focus-row mt-[1.6rem] flex items-center gap-[1.2rem] rounded-[1.4rem] px-[2rem] py-[1rem] text-[1.6rem] text-ink-dim">
            <Clip className={`h-[2.2rem] w-[2.2rem] ${clip ? "text-accent" : ""}`} />
            {clip ? t("Sends the last {n} seconds of the screen too. Press to leave them out", { n: seconds }) : t("Without the last seconds of the screen. Press to add them")}
          </button>
        )}
      </div>
    </Sheet>
  );
}
