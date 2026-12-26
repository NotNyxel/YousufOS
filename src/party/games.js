import { BicepsFlexed, Brain, Dices, Flag, HatGlasses, MessageCircleQuestionMark, Pencil, Zap } from "lucide-react";

// points: what counts at the end is a score, not a place.
export const PLAY = [
  { id: "trivia", points: true, Icon: Brain, color: "#2f74d0", least: 1, en: "Quiz", ar: "مسابقة", hint: "Ten questions. Quick answers earn more" },
  { id: "draw", points: true, Icon: Pencil, color: "#c2456f", least: 2, en: "Draw and guess", ar: "ارسم وخمّن", hint: "One draws on the phone, the others guess" },
  { id: "race", Icon: Flag, color: "#c07a1d", least: 1, en: "Camel race", ar: "سباق الهجن", hint: "Tap as fast as you can" },
  { id: "ludo", Icon: Dices, color: "#2a8a5f", least: 1, en: "Ludo", ar: "لودو", hint: "For up to four. The TV fills in when you're alone" },
  { id: "spy", points: true, Icon: HatGlasses, color: "#6b46b8", least: 3, en: "Out of the loop", ar: "برا السالفة", hint: "Everyone knows the word but one. Find out who" },
  { id: "bluff", points: true, Icon: MessageCircleQuestionMark, color: "#b3363f", least: 2, en: "Bluff", ar: "الكذبة", hint: "Make up an answer the others will believe" },
  { id: "tug", Icon: BicepsFlexed, color: "#a5682a", least: 1, en: "Tug of war", ar: "شد الحبل", hint: "Two teams, however many you are" },
  { id: "tap", points: true, Icon: Zap, color: "#0f8585", least: 1, en: "Quick tap", ar: "أسرع إصبع", hint: "Tap the moment the colour changes" },
];
