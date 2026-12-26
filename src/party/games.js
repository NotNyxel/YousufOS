import { Armchair, BicepsFlexed, Bomb, Brush, CarFront, Crown, Goal, Hash, Palette, Brain, Dices, Flag, HatGlasses, MessageCircleQuestionMark, Pencil, Zap } from "lucide-react";

// points: what counts at the end is a score, not a place.
export const PLAY = [
  { id: "trivia", points: true, Icon: Brain, color: "#2f74d0", least: 1, en: "Quiz", ar: "مسابقة", hint: "Ten questions. Quick answers earn more" },
  { id: "draw", points: true, Icon: Pencil, color: "#c2456f", least: 2, en: "Draw and guess", ar: "ارسم وخمّن", hint: "One draws on the phone, the others guess" },
  { id: "race", Icon: Flag, color: "#c07a1d", least: 1, en: "Camel race", ar: "سباق الهجن", hint: "Jump over what's in the way. Perfect jumps give a sprint" },
  { id: "ludo", Icon: Dices, color: "#2a8a5f", least: 1, en: "Ludo", ar: "لودو", hint: "For up to four. The TV fills in when you're alone" },
  { id: "football", Icon: Goal, color: "#2c7a3f", least: 1, en: "Football", ar: "كرة قدم", hint: "Two teams, and your phone is the joystick" },
  { id: "bumpers", points: true, Icon: CarFront, color: "#c2571d", least: 1, en: "Push off", ar: "ادفعهم", hint: "Push the others off before the floor runs out" },
  { id: "bomb", Icon: Bomb, color: "#8a3f9c", least: 1, en: "Pass the bomb", ar: "القنبلة", hint: "Touch someone to give it away before it goes off" },
  { id: "chairs", Icon: Armchair, color: "#a8324f", least: 1, en: "Musical chairs", ar: "لعبة الكراسي", hint: "When the music stops, find a chair" },
  { id: "paint", Icon: Brush, color: "#1e7fa8", least: 1, en: "Paint the floor", ar: "لوّن الأرض", hint: "Cover the most floor with your colour" },
  { id: "recall", points: true, Icon: Palette, color: "#5a55c9", least: 1, en: "Colour memory", ar: "ذاكرة الألوان", hint: "Remember the colours and repeat them" },
  { id: "count", points: true, Icon: Hash, color: "#14806f", least: 1, en: "How many?", ar: "كم العدد؟", hint: "Count them before they're gone" },
  { id: "likely", points: true, Icon: Crown, color: "#a9740f", least: 3, en: "Who's most likely?", ar: "مين فينا؟", hint: "Point at someone and see if the others agree" },
  { id: "spy", points: true, Icon: HatGlasses, color: "#6b46b8", least: 3, en: "Out of the loop", ar: "برا السالفة", hint: "Everyone knows the word but one. Find out who" },
  { id: "bluff", points: true, Icon: MessageCircleQuestionMark, color: "#b3363f", least: 2, en: "Bluff", ar: "الكذبة", hint: "Make up an answer the others will believe" },
  { id: "tug", Icon: BicepsFlexed, color: "#a5682a", least: 1, en: "Tug of war", ar: "شد الحبل", hint: "Two teams, however many you are" },
  { id: "tap", points: true, Icon: Zap, color: "#0f8585", least: 1, en: "Quick tap", ar: "أسرع إصبع", hint: "Tap the moment the colour changes" },
];
