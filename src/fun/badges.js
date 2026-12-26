// Badges: silly things to earn. test(stats) says when.
import { topOf } from "./stats";
const done = (k, n) => (s) => (s.done[k] || 0) >= n;
export const BADGES = [
  { id: "hello", icon: "👋", title: "Hello, TV", hint: "Watch something for the first time", test: (s) => topOf(s.channels).length + topOf(s.apps).length > 0 },
  { id: "owl", icon: "🦉", title: "Night owl", hint: "Still watching after 2 in the morning", test: (s) => (s.late?.m ?? 0) >= 120 },
  { id: "sofa", icon: "🛋️", title: "Part of the sofa", hint: "5 hours of the same channel", test: (s) => (s.longest?.m || 0) >= 300 },
  { id: "zap", icon: "⚡", title: "Remote thief", hint: "Change the channel 500 times", test: (s) => s.zaps >= 500 },
  { id: "tour", icon: "🧭", title: "World tour", hint: "Watch 30 different channels", test: (s) => Object.keys(s.channels).length >= 30 },
  { id: "loyal", icon: "💛", title: "True love", hint: "50 hours of one channel", test: (s) => (topOf(s.channels)[0]?.[1] || 0) >= 3000 },
  { id: "week", icon: "📅", title: "Regular guest", hint: "Use the TV on 7 days", test: (s) => s.days >= 7 },
  { id: "hundred", icon: "💯", title: "Hundred club", hint: "100 days with the TV on", test: (s) => s.days >= 100 },
  { id: "shop", icon: "🛒", title: "Shopping boss", hint: "50 things on the shopping list", test: done("item", 50) },
  { id: "post", icon: "📝", title: "Note taker", hint: "10 notes on the family board", test: done("note", 10) },
  { id: "cinema", icon: "🎬", title: "Projectionist", hint: "Show 10 files from a phone", test: done("file", 10) },
  { id: "loud", icon: "🎉", title: "Loud crowd", hint: "Send 100 reactions", test: done("react", 100) },
  { id: "team", icon: "🕹️", title: "Game night", hint: "Finish a phone game together", test: done("game", 1) },
  { id: "champ", icon: "🏆", title: "Champion family", hint: "Finish 10 phone games", test: done("game", 10) },
  { id: "poke", icon: "🫵", title: "Leave me alone!", hint: "Poke the little friend 25 times", test: (s) => s.pokes >= 25 },
  { id: "secret", icon: "🗝️", title: "Secret agent", hint: "Find a secret code", test: (s) => s.codes.length >= 1 },
  { id: "master", icon: "🧠", title: "Code breaker", hint: "Find every secret code", test: (s) => s.codes.length >= 6 },
  { id: "early", icon: "🌅", title: "Early bird", hint: "An hour of TV between 5 and 7 in the morning", test: (s) => s.hours[5] + s.hours[6] >= 60 },
];
export const newBadges = (s) => BADGES.filter((b) => !s.got[b.id] && b.test(s));
