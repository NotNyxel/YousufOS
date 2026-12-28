# Changelog

Every YousufOS release. Install a release on the TV laptop with
`sudo apt install ./YousufOS_<version>_amd64.deb`, or let the TV update itself
(Settings → Updates, from 1.7.0).

The source code in this repository starts with 1.7.0. Earlier versions are available as installers on their releases.

## 4.6.4 · 28 December 2026

**On the TV**

- What you were watching carries on by itself after the Adhan and the dua. Before, the channel closed and you were left at the Live TV list. The same for films (from where they were) and after reminders.
- An update asks first: Update now, Later, or Skip this version. It only asks on a quiet home screen, never in the middle of something or shortly after the Adhan. Whoever likes updates to install by themselves can switch that on in Settings → Updates; it then waits until nobody has used the TV for ten minutes.
- After an update YousufOS should open again, not another app that was used before it.
- How long the dua after the Adhan stays can be chosen: Settings → Prayer & Adhan, from 5 seconds to 5 minutes, or until someone presses OK.
- On the Qur'an page, Up from the list goes to the tab you're on instead of opening another one.

**On a computer**

- The Windows version comes with its own video player (mpv's library), so nothing has to be installed for Live TV. On Ubuntu it's installed along with YousufOS.
- Falcon Mode: the Qur'an, Live TV and the cameras no longer need the web version. Live TV shows a small picture of the channel you're on.
- A channel carries on after the Adhan here, too.

## 4.6.3 · 28 December 2026

- The istighfar reminder goes through all its phrases. Whenever YousufOS had started again it began with the first one again, so that one came far more often than the others. Now it carries on with the next.
- Today's hadith no longer says its last four again around New Year.

## 4.6.2 · 28 December 2026

- **The news bar scrolls again.** All the headlines go by in one line without end, instead of one source at a time, whatever Settings → Appearance → Visual effects is on. Only the bar itself is drawn again as it moves, so it doesn't slow the TV down.

## 4.6.1 · 28 December 2026

**On the TV** (Falcon Mode)
- **The news bar is fixed.** Long headlines glide to their end instead of being cut off, each new one slides in, and the first letters and the gold label are no longer darkened.
- **Moving around is smoother.** The highlight and long lists glide without the whole page being drawn again and again.

**On a computer** (Falcon Mode)
- **Settings and search don't use the web version's pages any more.** They look the same and open at once.
- Pressing a channel on the home screen plays it. Before, nothing happened.
- The screensaver no longer starts while you're using the keyboard.
- The Ctrl shortcuts and F11 work.

## 4.6.0 · 27 December 2026

**Falcon Mode on the TV is quicker** (Settings → Experimental)
- **The menu shows each page at once.** Every entry you pass has its page right there, with no waiting, and the gold mark no longer trails behind.
- **No more flashes.** A page used to vanish before the next one faded in. Now one simply takes the other's place.
- **Fewer stutters.** Pages are prepared while nothing is happening and drawn once, not again for every logo that arrives. The clock, weather and wallpaper wait until you've stopped moving.
- After an update the TV prepares YousufOS overnight, so it doesn't start slow again.

**Recording on the TV** (Falcon Mode, internet channels)
- In Live TV, press yellow on a channel, then *Record*: from half an hour to six hours. While watching one, the blue button records it for two hours.
- They're in Live TV under *Recordings*, and on your phone (Files), where you can also set one for later.
- It goes on while you use another app, and stops before the TV's storage is full. Settings → Live TV has the quality.
- Channels from the dish can't be recorded.

**Games**
- Phones and iPads get in more reliably: the TV used to hang up on anyone who took more than 20 seconds to type their name.
- The TV says when a phone has reached it, and what to check when none does. If it has two addresses, it shows both.

- Apps with only a square icon show all of it.

## 4.5.0 · 27 December 2026

**Falcon Mode on the TV is complete: no web engine at all** (Settings → Experimental)
- **Everything is Kotlin now.** After the home screens, Live TV and Settings, this adds the Qur'an with its reader and recitation, cameras, searching and asking, Jellyfin (films, series, music, downloads, watching together), the first setup, the Kids profile and Simple mode, the Adhan and every reminder, screensavers, updates, badges and your family's year, photos and documents from a phone, and the phone panel itself.
- **All sixteen games too**, with the page the phones open. Those looking on see the TV's real picture, moving as it does there.
- **Nothing runs underneath any more.** The web version isn't even started, so nothing is loaded twice, and a page doesn't have to wait for it.
- **Switching Falcon Mode starts YousufOS again**, only in the version you chose. If it stops twice in a row, the web version comes back by itself.
- Your badges, statistics and Jellyfin sign-in come along.

**On computers**
- **One window.** Falcon Mode and the web version showed up as two YousufOS windows in Alt+Tab. Now only the one you're looking at is there.
- Switching Falcon Mode starts YousufOS again here as well.
- Home, Prayer, Apps and News are the Rust pages so far. The rest still opens in the web version, and is what comes next.

## 4.2.0 · 27 December 2026

More of Falcon Mode runs without the web engine (Settings → Experimental).

- **On the TV: every home layout.** Cinema, Discover, Mosaic and Calm are written in Kotlin now, like Classic and Guide, with the menu on top, Ramadan times and the family board.
- **On the TV: Live TV in the menu is the real one.** Resting on it shows the channel list itself, with your channels, what's on, logos and every category; going in only moves the highlight. Searching for a channel and the on-screen keyboard are part of it.
- **On the TV: Settings**, all of it, with finding a setting by name.
- **On computers:** the Cinema, Discover, Mosaic and Calm home screens are written in Rust.
- Going between these pages no longer waits for the web engine.

## 4.1.1 · 27 December 2026

- **One Falcon Mode.** "Kotlin only" on the TV and the early Falcon Mode on computers are part of Falcon Mode now: one switch in Settings → Experimental. If yours is on, there's nothing to do. Home (Classic and Guide), Prayer, Apps and News run without the web engine; the other pages open as before.
- **Switching pages.** The page you leave stays until the next one is really there, with a small ring if that takes a moment, instead of standing still or going blank. Pages Falcon Mode shows by itself are no longer prepared a second time in the background, which leaves more memory for the others.
- With a PIN on Settings, the new pages work too.

## 4.1.0 · 27 December 2026

- **Live TV from the top menu (Cinema and Discover) looks the same before you go in.** While the highlight was still on the menu the page was a plain copy: no programmes, no favourites, and an empty list that didn't say why. Now it shows what's on, the first channel's programme with its bar, hearts, logos, and "Loading channels…" or the reason when there's nothing. Going down only moves the highlight.
- In Falcon Mode the last letter of some names was cut ("Gulf", "Official channels"). Not any more.

**The start of YousufOS without a web engine.** Both parts are early, and switched off until you turn them on in Settings → Experimental.

- **On the TV: "Kotlin only (early)".** The home screen (Classic and Guide), Prayer, Apps and News, written completely in Kotlin.
- **On computers: "Falcon Mode (early)".** The same pages, written completely in Rust and drawn by the graphics card. Computers have an Experimental page now.
- Every other page opens as before, and the two hand over to each other. If the new version stops twice, YousufOS goes on without it until you switch it on again.

## 4.0.0 · 27 December 2026

**Falcon Mode is complete**
- Every screen has been drawn by the TV and compared with the original in blocks of 5 × 5 pixels: all pages and settings, Jellyfin, the windows, the games, photos and documents from a phone, in English and Arabic, dark and light.
- Fixed along the way: square corners on Jellyfin's posters, the highlight in Simple mode when its buttons are made smaller to fit, app icons shining through their tile, the pieces in Ludo, Word documents coming out too small, and a missing space in "سورة البقرة".
- Less work for the TV: Jellyfin's posters and the wallpapers no longer go through the web engine, and describing a screen asks for about half as much.

**Arabic**
- Letters that hang low (ي, ج, ح) lost their dots or tails in channel names, programmes and large titles. They're whole now, everywhere.
- The pause marks in the Qur'an (ۖ ۗ ۚ) sit on their word, as in a printed mushaf. They used to come from another font, small and beside it.
- An Arabic name in an English screen starts where the other names start.

**Fixed**
- A verse taller than the screen (2:282) can be read to its end: Down goes through the rest of it first.
- Light themes: the clock, the date and the side menu were dark on a dark picture on four of the home screens.
- Outlines cut off at the edge in Jellyfin and in the list of surahs.
- Cinema with only one or two apps no longer fills the screen with them.
- A very large interface size: the games' page, the side menu and Cinema fit again.
- The morning screen showed an empty bar when there was no weather.

## 3.8.0 · 27 December 2026

**A page for updates**
- Settings has its own Updates entry, and it opens a full page: the new version in large numbers, a progress bar with megabytes and the time left, and each step as it's done.
- What's coming is listed next to it. While the update downloads, the list goes through it one thing after another.
- It shows everything since the version this TV has, not only the last one. When there's nothing new, it shows what came with the last few.
- When an update installs by itself, this page says so before YousufOS closes and opens again, and a short message says which version it is now.

**Black bars at the sides**
- Hold OK while watching a channel: Fills the screen, Wider (nothing cut off), Zoomed in, or As it's sent. The TV remembers it for each channel.
- Internet channels are looked at, and widened by themselves when they have bars, also when the bars are part of the picture.

**Fixed**
- The update's progress in Settings was lost when leaving the section.

## 3.7.0 · 26 December 2026

**Falcon Mode draws everything**
- Not only the home screen: every page, menu, window and game is now drawn by the TV itself, in Kotlin. Apps, Search, Games, Prayer, Qur'an, Cameras, News, Settings, all six home layouts, Simple mode, Kids, the Adhan, the screensaver, the sleep timer, the keyboard and all the games, in every language, theme and font.
- Nothing swaps in or out any more. In 3.6.1 the TV's version was laid over the page and taken away again on pages that weren't ready, which made more work than it saved and could freeze while switching pages quickly. Now the page behind is never painted at all, and only what changed is sent to the TV.
- Scrolling is the TV's own as well: lists glide with the highlight.
- The 3D dice are drawn by the TV too.
- It switches itself off only if YousufOS really stopped twice in it, not when an update or the power happened to come in between.

**Checked**
- 75 screens compared with the page behind them in blocks of 5 × 5 pixels, and over 1,100 presses of the arrows: they lead where they did before.

**Fixed**
- The name under an app belonged to another app after the first change.
- The verse numbers of the Qur'an sit inside their ornament on Android.
- Closing a window left nothing highlighted in some cases.

## 3.6.1 · 26 December 2026

**Falcon Mode (experimental, Android TV)**
- Settings has a new section, Experimental, for things that are still being tried out.
- "Fast Live TV" moved there and is now called Falcon Mode. Besides Live TV, the TV now also draws the side menu and the home screen itself, in Kotlin (Android's own language), instead of the web engine: the highlight no longer waits for it. For the Classic, Guide, Mosaic and Calm layouts; the other pages follow one by one.
- If Fast Live TV was on, Falcon Mode is on. If the TV stops while the home screen is drawn this way, that part switches itself off until the next update.

**Home screen: Guide**
- Guide no longer repeats the Live TV channel list. The channel you watched last is one large card with what's on now and next, your own channels are cards below it, and "All channels" opens Live TV.

**Live TV**
- The small picture has round corners, and the line beside the channel's details is gone.

**Fixed**
- Closing the sleep timer menu left nothing highlighted.

## 3.6.0 · 26 December 2026

**The game on your own phone, live**
- Phones no longer show a copy of the TV's screen. They draw the game themselves and only what you need: the pitch around your own player (with an arrow to the ball, the bomb or a free chair), your own lane in the camel race, the rope, the Ludo board, the drawing as it's drawn.
- Your player moves the moment your thumb does, also on slow Wi-Fi.

**The leader's phone** (👑) runs the games
- Pause, skip, start again, choose another game, or make someone else the leader, at any time.
- When the leader does nothing after a game, anyone can go on. Nobody has to look for the remote.

**Ludo** has a 3D dice that's really thrown.

## 3.5.2 · 26 December 2026

- The Games page shows the code to scan straight away, beside the games. There's no second page in between any more; choosing a game starts it.
- With sixteen games, the list on the host's phone ran off the top of the screen and the first games couldn't be tapped. Fixed.

## 3.5.1 · 26 December 2026

- The Windows installer, missing from 3.5.0, is back. Nothing else changed.

## 3.5.0 · 26 December 2026

**Eight more games**, sixteen now
- With the phone as a joystick: Football, Push off, Pass the bomb, Musical chairs and Paint the floor.
- Colour memory, How many? and Who's most likely? (مين فينا؟).
- Someone alone gets three players of the TV's own in the joystick games.

**Drawing**
- Four sizes, sixteen colours, a bucket to fill, an eraser, undo and redo.
- Lines are smooth curves, and appear on the TV as if drawn by hand instead of in jumps.
- Letters appear on the phones too as time runs out, and at the end everyone votes for the best picture.
- A big sheet of paper on tablets and computers.

**Camel race** is no longer just tapping: jump over what's in the way. A perfect jump gives a sprint.

**Less repetition**
- The quiz has 260 questions (it had 85), with riddles as a new kind. What you've been asked comes back last.
- Twice as many things to draw, words for Out of the loop and facts for Bluff.

## 3.4.0 · 26 December 2026

**Live TV**
- The fast Live TV page could open itself again and again when the TV closed it, which most likely is what froze the TV. It now opens once; if it closes by itself twice, the older page is used. If you had switched it off: Settings → Live TV → Fast Live TV.

**Games**
- The Games page is now only the games for everyone, played with phones. The games for the remote are gone.
- Four new ones: Out of the loop (برا السالفة), Bluff, Tug of war and Quick tap.
- As many phones as you like. A phone that taps Join several times, or whose Wi-Fi drops, stays one player with its points.
- Everything is in step: countdowns end together on the TV and all phones, and a press that gets lost on the way is sent again.
- "Just watch": look on, send a 👏 or 😂 to the TV, and ask to play. The first phone decides who plays: let someone in, swap them for a player (seat and points stay), or take someone off.
- 📺 shows the TV's screen on the phone.
- Tablets and computers have a layout of their own, and a keyboard works too.
- 3, 2, 1 before every game, and more movement everywhere.

## 3.3.2 · 26 December 2026

- **Opening Live TV leaves a trail** (Android TV). The TV can still stop when Live TV opens, with the older page too, and it isn't known yet why; the small live picture, which starts the dish tuner by itself, is the likely part. Every step is now written to the disk before it's taken. If the TV stops and the plug has to be pulled, YousufOS says at the next start which step it was, switches the live preview off and uses the older page. The steps go along with bug reports.
- Correction to 3.3.1: the photo of the page it blamed can't be the whole story, since the older page never used it.

## 3.3.1 · 26 December 2026

- **Fixes the TV freezing when Live TV opens** (Android TV, 3.3.0). 3.3.0 photographed the page behind Live TV and kept the photo on the graphics chip; that's the one thing it did that no version before had, and it's gone. The native screen now draws its background and side menu itself. That also means no blink of the words the first time.
- **YousufOS can't stay stuck any more** (Android TV). If the app or its page doesn't respond for 25 seconds, it notes what it was doing and starts itself again. If Live TV was open at the time, the older Live TV page is used until the next version. The note goes along with bug reports.

## 3.3.0 · 26 December 2026

- **The wallpaper is back behind every page** on Android TV and wherever *Effects* is set to *Performance*: out of focus, dark enough to read on, and different with each photo. It's painted once per photo, so it costs the TV no more than the plain background that was there since 3.0.
- **Live TV has one look** (Android TV). The page seen from the side menu and the native screen that opens in its place now have the same background, side menu, icons and positions. It also opens by itself once the highlight is on the page, even if something was in the way at first.
- **No box around the preview.** Moving to another channel shows the page where the picture was, with nothing showing at the edges; the picture fades in when there is one.
- **Going back from a channel**: a TV needs about half a second to make its picture smaller, so it no longer shows that. The list comes up first and the picture joins it once it fits.
- The banner and the OK menu over a channel use the interface's own font.
- **A new look for the Windows installer**, with its own pictures, words and icon.

## 3.2.1 · 26 December 2026

- **Search in the OK menu** (Android TV): the green button. Letters appear beside the list and channels are found while you type, in English or Arabic, or by number with the remote's number keys. Left goes to the channels, OK opens one. It works for the dish and for internet channels. With the menu closed, green still changes subtitles, and so does the subtitles button.
- **Simple mode, All channels**: OK opens the whole menu, with the categories, your favourites and every coloured button. In Simple mode's other kinds of channel the menu stays one list, with favourite, search and sound.

## 3.2.0 · 26 December 2026

**No sound on satellite channels**, most likely because of 3.1.0: its silent preview could leave the TV's tuner muted for whatever opened it next. The sound is now switched back on whenever the preview lets go, and for every channel that opens.

**Live TV is a native Android screen now** (Android TV). It looks the same, but it's built like a TV app instead of a web page:

- **Up and down as fast as you can press.** The list paints itself, and a press only changes where the highlight is headed, so nothing piles up. Hold the button and a long list goes by faster.
- **The small picture is the channel.** Press OK and it grows to the whole screen, the same picture still playing: a dish channel isn't tuned again. Back shrinks it to its corner. An internet channel can pause for a moment while it switches from the small stream to the full one.
- Passing over channels doesn't touch the tuner. It tunes once the highlight rests, and coming back to the channel that's on shows it at once.
- Internet and dish channels play in the same screen, so favourites can mix them.
- After ten minutes without a button it goes back to the interface, so the screensaver can start.
- *Settings → Live TV → Fast Live TV*: off brings back the older page, if anything is wrong on your TV.

Also: moving the highlight on every other page no longer looks through the pages waiting in the background.

## 3.1.0 · 26 December 2026

**A new Live TV page**, one for everyone, in place of the choice between cards and a list:

- **Categories down the side**, all in view, in place of the row that ran off the screen.
- **Thin rows** with the number, the name and what's on, easy to read from the sofa, with a logo only where there is one.
- **The highlighted channel on the right**: what's on, until when, and what's next.
- **A live preview** (Android TV) under it: stay on a channel for a second and its picture starts, from the dish or the internet. *Settings → Live TV → Live preview*: picture only, with sound, or off.
- **Recent**: the last channels watched, on their own.
- The coloured buttons and holding OK do what they did. P+ and P− go a screenful.
- Lighter for the TV: only the rows around the highlight exist, however many channels the dish has.

## 3.0.1 · 26 December 2026

From the first speed test on a real TV:

- **Pages open much faster.** Home, Live TV, Apps, Prayer, Qur'an and Settings stay ready behind the one that's showing, instead of being built again each time. They're made ahead while nobody is pressing anything, and only when the TV has memory to spare.
- The moving wall in the speed test is fair to TVs with little memory now: Android had it painted anew for every frame, which none of the real pages do. Its number can't be compared with older versions.
- Opening a section of the settings from elsewhere puts the highlight on that section.

## 3.0.0 · 26 December 2026

**Lighter and smoother**, above all on TVs with a weak graphics chip (*Visual effects: Performance*, the usual setting on Android TV):

- **The screen rests when nothing happens.** The news ticker made the TV draw the whole screen 60 times a second, all day. In Performance, headlines now come one at a time. Nothing else moves without end either.
- **Fewer layers.** Pages kept three to six full screens stacked on each other after they had opened. Now it's one or two.
- **No more running on after you let go.** An arrow held down waits for the TV to draw each step.
- **Lists glide** instead of jumping, on the graphics chip's own time.
- **Cheaper steps**: shadows and colour fades that were painted again for every frame are gone in Performance. A press in Settings, News or the Guide home takes the TV about a third of the work, or less.
- **Bug clips no longer get in the way**: the screen is only read when it has settled, never while something moves.
- **Pages are easier to read.** Their dark ground was hidden behind the photo; it's back where it belongs.
- **A better speed test** (Settings → System): the TV walks through its real pages by itself and measures every press. The results go along with bug reports.

**Ask the TV**, in English or Arabic:

- "Al Jazeera", "channel 12", "open YouTube", "surah Al-Kahf", "play … on YouTube".
- "Remind grandma at 8 to take her medicine", "in 20 minutes", "tomorrow at 9", "every Friday", "after Maghrib". Reminders can now also come just once.
- "Add milk and eggs to the shopping list", "what's on the shopping list", "leave a note…".
- "When is Maghrib", "how many days until Ramadan", "what's the weather tomorrow", "when does Al Ain play", "when is Sara's birthday".
- "Turn off the TV in 30 minutes", "louder", "turn on the living sky", "what can you do".
- On the TV it's part of *Ask & search*; on phones it's above the remote, where the keyboard's microphone works too. On TVs with a voice window there's a *Speak* button.
- It's understood on the TV itself. No AI service, and nothing you ask is sent anywhere, except a search you make on YouTube.

## 2.11.1 · 26 December 2026

- **The phone games on Android TV.** 2.11.0 came out without its Android package; this one has it. A release now only goes out when the TV's package is in it.

## 2.11.0 · 26 December 2026

**Play together with your phones.** Open *Games* on the TV and scan the code: the phone is the controller. Nothing to install and no pairing, so visitors can join too; up to eight players on the home Wi-Fi.

- **Quiz**: ten questions about Islam, the Emirates, the world, nature and football. Quick answers earn more. Each phone shows them in its own language, Arabic or English.
- **Draw and guess**: one draws on the phone, the drawing appears on the TV, the others type what it is, in either language.
- **Camel race**: tap left, right, left, right. With one phone, two of the TV's own camels run along.
- **Ludo**: two to four players with two pieces each. The TV plays for anyone who leaves, and against you when you're alone.
- The first phone picks the games, or use the remote. A phone that locks or reloads goes on where it was.
- The game waits during the Adhan. Back now closes the Adhan first when a game is open, in the other games too.
- **Kept apart**: the games have a small server of their own, open only while the games are. Players can't reach the remote, the settings or anything else on the TV.

## 2.10.0 · 26 December 2026

Just for fun. Anything that changes how the TV looks is off until someone turns it on, in the new *Settings → Fun* (also on the phone panel).

- **A living sky**: a drawn wallpaper of the desert that follows your own prayer times. It gets light at Fajr, turns gold at Maghrib, and has stars and the real moon at night. When it rains outside, it rains on the TV.
- **A little friend**: a falcon or an oryx on the home screen, with a name you choose. It sleeps at night, wears a hat on birthdays, knows when your team plays, and hides if you poke it too much.
- **A welcome when the TV turns on**: a short animation with a tune, different on Eid, National Day and birthdays. Silent at night, and any button skips it.
- **Reactions from phones**: tap 😂 or ⚽ under the remote on the phone and it floats up the TV, over channels and films too.
- **Badges**: 18 silly things to earn, on the Games page.
- **Your family's year**: the most watched channel, the latest night, who filled the shopping list. It counts from this version on. What's counted stays on this TV and goes nowhere else, not even into backups or bug reports.
- **Secret codes**: some four-digit numbers typed on the home screen do something. One of them is a game.

## 2.9.0 · 26 December 2026

- **The phone panel in Arabic.** It follows the phone's own language, right to left; More → Language changes it. Each phone has its own, whatever the TV uses.
- **Family board**: a shopping list, notes and birthdays, added by anyone from the panel's new *Family* tab. What matters now shows on the home screen in every layout; OK opens the whole board, where the shopping can be ticked off with the remote. *Family board* can also go on a remote button.
- **Football**: follow up to twelve teams (UAE, Saudi and the big European leagues, national teams) and see their next matches in the TV's own time. Before they start the TV says so: a window with a button to the channel you chose for that competition, or a line at the top while a channel or film is playing. Phones can be told too.
- *Settings* moved under *More* on the phone panel, to make room for *Family*.
- Messages over a satellite channel stay long enough to read.

## 2.8.2 · 26 December 2026

- **One button, two jobs**: a remote button can be set to *Subtitles, hold for Simple mode* (Settings → System → Remote buttons). A quick press changes the subtitles while something plays; holding it for a second switches Simple mode, so nobody does that by accident. A subtitle button that was already set to Simple mode changes to this by itself.
- *Work in every app* says so when the TV keeps switching it off.

## 2.8.1 · 26 December 2026

- **The remote's set-up buttons stay on.** Android can switch YousufOS's button service off, for example when the TV force-stops the app. YousufOS now turns it back on by itself when it's allowed to (the adb permission). *Work in every app* (Settings → System → Remote buttons) can now also turn it off, and then it stays off.
- **The keyboard button** on ClassPro remotes is told apart from the real 0 by its own code, so pressing it soon after a number works too.
- The button tester also shows which device a button came from.

## 2.8.0 · 26 December 2026

**Report a bug** takes the place of *Call me*, and anyone can use it:

- **With the last 30 seconds of the screen** (Android TV): a short video of what happened before the report, with the buttons that were pressed written on it.
- **The details that help fix it** come along: version, TV, layout, last channel, buttons, pages opened and errors.
- **From the TV or any paired phone.** Pick what's wrong or write it. On the TV it's in Settings → Phone & Remote, on a big button in Simple mode, or on a remote button; on a phone under More.
- **It arrives in your Discord messages with the video**, and what you write back shows on the TV. The last ten are also on the phone panel: More → Bug reports.
- **Private by design**: those seconds stay in memory and are thrown away unless someone sends a report. Other apps are never recorded, nor anything while a PIN or password is typed. The clip can be left out, or turned off altogether. Dish video may come out black.

If *Call me* was on, *Report a bug* is on now, in the same places.

## 2.7.0 · 26 December 2026

**Show anything from a phone on the TV** (the panel's Watch tab):

- **Videos start right away.** The TV plays while the phone is still sending, and asks for the part it needs next, so moving through a film works too. Before, all of it had to arrive first, and 300 MB was the most.
- **Several photos at once**, as a slideshow. iPhone photos (HEIC) work.
- **PowerPoint, PDF, Word, Excel, CSV and text files.**
- **The phone is the clicker**: next and previous for photos and slides, and a slider with pause for films. The TV's own remote works as well.

**Watch on your phone.** The phone button beside a channel plays it right there, while the TV shows something else; several people can watch different channels. *Watch here* takes over what's on the TV, and *Move to the TV* sends it back. Dish channels work when the same channel is also on the internet: Android doesn't let apps pass on the tuner's picture.

**People.** Each phone has its own name, colour and *My channels*. New phones can watch, send files and use the remote, but not change the TV, until someone with full control allows it (More → People). Phones paired before this keep full control.

## 2.6.0 · 26 December 2026

**The phone panel is new.** It wears the TV's own theme and accent, and has everything added since 1.8:

- **Remote**: a little TV shows what's on, and *See the screen* fetches a picture of it (Android TV; video comes out black). Channel up / down, mute, numbers and the coloured buttons, and arrows and volume that repeat while held.
- **The arrows work in other apps too**, like YouTube (Android 13 and later, with the button service on: Settings → System → Remote buttons).
- **Watch**: My channels, Satellite and Internet, with what's on now. Find one by name or number, star it, hide it.
- **TV**: put a message on the screen, open a page, pick the layout and theme by picture, reminders, Simple mode and its big buttons, the Kids profile.
- **Settings** are searchable, and now have the call button, the settings lock and hidden channels.
- What's on stays at the bottom of every tab, with play / pause.

**Discord messages straight to you.** *Call me* can send a direct message from your own bot, and **what you write back shows on the TV**, even after the message box was closed. The panel's Settings tab → *Call button and Discord* walks through it in four steps.

## 2.5.0 · 26 December 2026

- **Choose a layout by its picture**: Settings → Appearance shows all six, drawn small; OK wears one straight away. Also in the first-time setup and on the phone panel, and *Next layout* can go on a remote button.
- **Live TV as a list** (Settings → Live TV → *Live TV shows channels as*): number, name, what's on now, how far along it is and what's next. The coloured buttons, holding OK and P+ / P− work as they do on the cards.
- **Settings are grouped** (Look, TV and apps, Prayer and reminders, Sound and news, Family, This device), and **Find a setting** searches all of them by name, in your language.

## 2.4.0 · 26 December 2026

Three more layouts (Settings → Appearance → *Layout*):

- **Guide**: television first. Your channels, then all of them, in a list with what's on now, how far along it is and what comes next, like a receiver, with the time, the next prayer and six apps at the side. P+ and P− move a screenful.
- **Mosaic**: everything at once on big tiles that keep themselves up to date: the channel you were watching, the time and weather, the next prayer, the ayah of the day, the news and six apps.
- **Calm**: the picture, a very large clock and a short list of words. No menu; Back returns to it from anywhere.

## 2.3.0 · 26 December 2026

- **Discover**, a second new layout (Settings → Appearance → *Layout*): rows with your apps, what's on now, Jellyfin, prayer times and the news. The top of the screen always tells you about what you're pointing at: the programme on that channel with its times and what's next, the app, the prayer, the story.
- Channels without a logo show their name on the card.
- Cinema: easier to read with the light themes.

## 2.2.0 · 26 December 2026

- **Layouts**: YousufOS can now look different. Settings → Appearance → *Layout*. Everything stays where it is until you choose another one, and only the layout in use is loaded.
- **Cinema**, the first new one: full-screen pictures, a menu along the top, a slide with what you were watching, the next prayer, the ayah of the day and the news, your apps in a dock, and rows with your channels (and what's on now), Jellyfin and the rest of the apps.
- The channels you watched last are remembered and come first in *My channels*.
- Left and Right stop at the end of a row instead of jumping to another one.
- The clock in the menu follows the interface language.

## 2.1.1 · 25 December 2026

- **Fixed: in Simple mode with four or more buttons, the clock went off the top of the screen.** Two rows of buttons now have a clock on one line, and everything shrinks to fit at any interface size.

## 2.1.0 · 25 December 2026

### Faster
- **Starts quicker**: only the home screen is loaded at first; the other pages follow while nothing else is going on.
- **Live TV no longer freezes while the internet channel lists are sorted**: the work is done in short pieces, so the remote keeps responding.
- **A much smaller Android TV download**: the wallpapers are carried at the size a TV shows them.
- **Less memory**: one wallpaper is kept at a time instead of two, and photos aren't resized on the TV any more.
- **Speed test** (Settings → System): five seconds, and the results of earlier versions stay for comparison.

### Help for the family
- **Call button** (Settings → Phone & Remote): someone at the TV asks you to call, or says what isn't working, and your phone gets a notification. Through ntfy, which can answer "they saw your message", or a Discord webhook, which adds the version, the TV and any app errors to problem reports. It can be a big button in Simple mode or a button on the remote.
- **Settings lock** (Settings → System), optional: a PIN on the settings, and on leaving Simple mode if you want.

## 2.0.0 · 25 December 2026

### Live TV
- **A new channel menu**: press OK while watching. It shows the channels with what's on now, how far along it is and your favourites; ◀ ▶ switch category. The internet channels have it too.
- **The coloured buttons work on channels.** While watching: red favourite, green subtitles, yellow sound, blue hide (satellite). On the Live TV page: red favourite, green search, yellow options, blue hide.
- **What's on now and next** for satellite channels, on the cards, in the menu and when you change channel, whenever the broadcaster sends it.
- **Test channels are gone**: anything called TEST, Test 1, تجريبي and the like.
- **Channels that don't play are skipped** with Up and Down, and hidden after a few tries. *Check every channel now* goes through all of them. Bad weather or a loose cable doesn't count.
- **The same satellite channel twice shows once**, keeping the copy that works, HD first.
- **Hidden channels**: a list in Settings → Live TV brings any of them back.
- **My categories**: make your own from kinds, countries and single channels, and use them as Simple mode buttons too.

### For the family
- **Reminders at a set time** (Settings → Reminders), such as medicine: a big message with a sound over whatever is on. The channel pauses until someone presses OK, then carries on.
- **Straight to TV**: open the last channel or a category when the TV turns on (Settings → System).
- **First-time setup**: language, city, permissions, the satellite scan and Simple mode, step by step. Run it again from Settings → System.

### Remote
- **Button tester** (Settings → System): shows what every button on the remote sends.
- The keyboard button on ClassPro and similar remotes is recognised in more of the ways a TV can report it.
- *Work in every app* turns itself on when the TV has given YousufOS that permission.
- The on-screen keyboard has Arabic letters.

## 1.11.2 · 25 December 2026

- **Fixed: an arrow could be set up as another button by accident**, which left the menus unusable. The arrows, OK, Back, Home, numbers, volume and power now always keep their job, and any that were changed go back to normal with this update.
- **Reset the remote**: hold Back for 8 seconds (a countdown shows), or Settings → System → *Reset all buttons*.
- The keyboard button on ClassPro and similar TV remotes switches Simple mode on and off, without setting it up. Turn on *Work in every app* to use it inside other apps too.
- A newly set-up button does nothing until you choose its function.

## 1.11.1 · 25 December 2026

- **Fixed: moving down the side menu could stop at Live TV and jump into it.** It happened after Simple mode had been switched on and off.
- **Live TV opens much faster on TVs**: channels are drawn as you go down instead of hundreds at once.
- **Windows and Linux**: keyboard shortcuts (F1 shows them all), Ctrl+1…9 for the pages, Ctrl+F to search, Ctrl+M for Simple mode, F11 for a normal window, right click or Shift+Enter for favourites and options, and the mouse's side button for Back.
- Simple mode on a PC: *Full menu* now opens with a click.
- Settings → System shows only the controls of the device you're on: the remote on a TV; keyboard, mouse and controller on a PC.

## 1.11.0 · 25 December 2026

- **Simple mode**: a home screen with the time, the next prayer and a few big buttons, for someone who just wants to watch. To start with: News (goes straight to the first news channel), YouTube and the Qur'an channels. Up / Down stay inside that list, the number keys work like on a receiver, and names are larger.
- Settings → **Simple mode**: switch it on, choose what each of up to six buttons does (any kind of channel, your favourites, an app, the Qur'an, prayer times), start with the first or the last channel, and pick a remote button that switches it on and off. To leave it without that button, hold OK on *Full menu*.
- **Remote buttons can work in every app** (*Work in every app*), also over YouTube or Netflix and for buttons the TV normally keeps.
- Settings → **TV**: volume, the channel scan and the TV's own pages (Wi-Fi, picture, sound, Bluetooth, apps, language…) in one list.

## 1.10.1 · 25 December 2026

### Live TV
- **Satellite channels are sorted by hand, like a good receiver list**: Qur'an first, then kids, Egypt, Arabic series, films, sports, news and each country. About 880 Nilesat TV and radio channels are recognised by their satellite numbers, so the order holds whatever the TV called them, and in Arabic they show their Arabic names. The TV's own order is still there (Settings → Live TV → *Satellite channel order*).
- **Arabic Movies, Arabic Series, Foreign Movies and Foreign Series** are separate categories, for the dish and the internet lists.
- **Hide the categories you don't want**: Settings → Live TV → *Categories in Live TV*, or hold OK on a category.
- **Satellite, internet or both** (Settings → Live TV → *Channels in Live TV*), on TVs with a satellite tuner.
- While watching a satellite channel, OK (or the TV button) opens the channel list. The number keys work in the Live TV page too.

### Remote
- More buttons work: TV and guide (Live TV), apps grid (Apps), profile (Kids profile), gear (TV settings), SUBT (subtitles), audio, the number keys in Live TV, and the red dot (favourite). P+ / P- move a screenful at a time through the channels.
- **Set up a button** (Settings → System → *Remote buttons*): press any button on the remote and choose what it opens.

### Android TV and updates
- **Updates download properly on any internet speed.** The download was cut off after 25 seconds ("error decoding response body"), so only very fast connections ever got the whole file. It now has no time limit, carries on from where it stopped if the connection drops, and Settings shows the percentage. An automatic update that finishes downloading during a video or the Adhan waits until it's over before installing.

- **Android TV: the TV's own settings are one press away.** A **TV settings** button sits at the top of YousufOS's Settings (Wi-Fi, picture, sound, inputs, apps), and the remote's gear button opens them too. It also works with the TV's own home screen switched off.
- The installer also switches off Google TV's setup/recovery screen, which could take over the Home button from YousufOS. *Undo YousufOS* switches it back on.

## 1.10.0 · 25 December 2026

### Satellite channels (Android TVs with a built-in satellite tuner)
- **Live TV → Satellite**: the channels the TV's own tuner found on the dish, played full screen inside YousufOS. No more switching the TV's input to a receiver.
- Sorted into chips: all channels (in the TV's numbering), **Radio** (Qur'an and other radio stations) and kinds (News, Religious, Kids, Movies…), using the same names as the internet lists. Many channels get their logo from them too.
- While watching: ▲ ▼ or CH+ / CH− change channel, the number keys jump to a channel number, OK shows the channel name, Back returns to YousufOS.
- Favourites, search and the hold-OK menu work for satellite channels. The Adhan pauses the channel, and it comes back afterwards.
- The first time, YousufOS asks to read the TV's channel list (press **Allow**). If the TV hasn't scanned yet, **Scan for channels** opens the TV's own scan.
- Encrypted channels say so (they need an active card).

## 1.9.2 · 15 December 2026

For the laptop, Windows and Android TV.

### Adhan
- **Whatever is playing pauses when the Adhan starts and carries on by itself afterwards**: the same video, from where it stopped. This works for YouTube, Netflix, Shahid and other TV apps on Android TV, for YousufOS's own player (Live TV, Jellyfin) and for Qur'an recitation and music. On the laptop it covers mpv, the apps opened in Chrome and the apps inside YousufOS. A live channel picks up at "now". You can turn this off in Settings → Prayer & Adhan → *Carry on watching after the Adhan*.
- **The dua after the Adhan**: when the Adhan ends, «اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ…» is shown in the middle of the screen and read aloud. Settings → Prayer & Adhan → *Dua voice*: Kareem (built in), Kareem slower, any Arabic voice the TV or computer has, or text only.
- Reminder banners (iftar, suhoor, Laylat al-Qadr, istighfar) are centred, including in Arabic, and show the Arabic text only.

### Updates (Android TV)
- Updates no longer fail without a word. If the TV hasn't allowed YousufOS to install updates ("Install unknown apps" / "Unknown sources"), YousufOS shows what to do and opens the right setting. When Android asks for confirmation, the "Update" screen now opens properly (on some boxes, Xiaomi especially, it used to be blocked). If Android's normal installer refuses, **Install another way** uses Android's classic install screen.
- Settings → Updates shows whether this TV can update YousufOS by itself.

### Live TV
- **Many more channels**: the whole iptv-org catalogue plus the Free-TV list, which includes MBC 1, MBC 4, MBC 5, MBC Drama, MBC Bollywood and MBC Masr.
- **Sort the channel lists by Type, Country or Language** (Settings → Live TV).
- **Regions**: a checklist in Settings → Live TV picks which parts of the world appear in the lists and in search (the Gulf, the Middle East, North Africa, International and UK & North America to start with).
- Android TV: an extra set of sound decoders (FFmpeg). These help channels whose sound was silent on the TV's own decoder.

### Home screen
- The Ayah of the day and Today's hadith each have their own text setting: Arabic and English, Arabic only, or English only (Settings → Home Screen).

## 1.9.1 · 24 November 2026

For the laptop and Android TV.

### Remote and navigation
- Pressing ▼ at the bottom of a page (Apps, Settings…) no longer jumps into the sidebar and opens another page: it just stops.
- **Android TV:** no more controller (Xbox) button hints. Where the laptop says "Y", the TV says **Hold OK**, and "X" is **Play/Pause**. Holding OK on the remote now works everywhere Y does (favourite a channel, mark a film watched in Jellyfin…).
- **Android TV:** YousufOS detects the remote's buttons (coloured buttons, Channel ▲ ▼, Menu / Info, Play / Pause) and the remote guide in Settings → System only lists the ones it has. It updates when a remote or controller is connected.
- OK on the TV remote now selects when it's released, so holding it doesn't repeat.

### Live TV
- **Hold OK** (Y on a controller) on a channel adds it to Favourites, or opens a **quick menu**: play, favourite, small window, or record for 30 min / 1 h / 2 h / 3 h (recording on the laptop). Choose in Settings → Live TV → *Holding OK on a channel*.
- **Search channels** from the new Search button: any part of the name works, even with a typo, a missing space or another Arabic spelling ("aljazera", "mbc4", "الجزيره"). It looks through the list you're on, your favourites, the official channels and the big free lists.
- The main Search page finds channels the same forgiving way.

### Live TV through another country (ready, off until set up)
- Settings → Live TV → **Through another country (Tailscale)**: Live TV (and its small window and recordings) can go through a computer in another country over Tailscale, *Automatic* (only while the TV's internet is in the countries you pick, the UAE by default) or *Always*. Everything else stays direct. Setup guide: `docs/live-tv-proxy.md`.

### Keyboards
- Every text box takes a real keyboard plugged into the TV or the PC: typing, space, Backspace and Enter (search, Jellyfin search, addresses, passwords, and Backspace / Enter in PIN boxes).

### Windows
- **YousufOS for Windows**: each release now also has `YousufOS_<version>_x64-setup.exe`, for a Windows PC plugged into the TV. It updates itself from Settings → Updates (no password needed). Apps open in Chrome or Edge; Live TV uses the built-in player (install mpv for more channels).

### Wallpapers
- Settings → Backgrounds → **Wallpapers from**: your country (from Settings → Location, detected or chosen), the UAE collection (built in, works offline), around the world (a new mix every day), one country you choose, several countries you choose, or your own images.
- More photos in the world collection, starting with the UAE, Saudi Arabia and the rest of the Gulf and Arab world.

## 1.9.0 · 15 November 2026

YousufOS on Android TV.

### Android TV and Google TV
- YousufOS now also comes as an Android app (`YousufOS_1.9.0_android.apk`) for TVs with Android TV or Google TV built in, and Android TV boxes. It becomes the TV's home screen: the TV starts in YousufOS and the remote's **Home** button comes back to it.
- **The whole remote works:** arrows, OK and Back; Channel ▲ ▼ switch pages; Menu / Info jump to the sidebar; Play / Pause; the red, green, yellow and blue buttons open Live TV, Qur'an, Prayer and Apps. Volume, Power, Input and the remote's Netflix / YouTube buttons stay with the TV.
- **Apps** shows the TV's own Android apps. Apps YousufOS knows keep their YousufOS tiles, everything else installed is listed with its own TV banner, and known apps that aren't installed open in Google Play.
- **A new video player for Live TV, Jellyfin and cameras**, built on Android's own player: hardware decoding up to 4K, subtitles and audio tracks, resume, intro skipping. Live TV: ▲ ▼ or Channel ▲ ▼ change channel.
- **The Adhan interrupts other apps:** at prayer time YousufOS comes to the front over Netflix, YouTube or anything else.
- The camera / doorbell window and the Live TV small window float over other apps.
- The phone remote and admin panel work as on the laptop (`http://<TV address>:8686`); its buttons control YousufOS and its video player.
- Updates from GitHub install the new `.apk` (Android asks to confirm). The phone admin panel can send an `.apk` too.
- Settings → System has an **Android TV** section: the permissions YousufOS needs, the TV's own settings, and a remote guide.
- Visual effects start on *Performance* on Android TVs (smoother on TV chips).
- First install from a Windows PC with `scripts/install-android-tv.ps1`; see [docs/android-tv.md](docs/android-tv.md). It checks YousufOS works before making it the home screen, and `-Undo` brings the TV's own home screen back.

### Automatic updates
- Android TVs install new versions by themselves (Android 12 and newer, after the install script; older TVs show Android's *Update* screen once). Never during a video or the Adhan. Settings → Updates → *Install updates automatically*.
- The YousufOS repository is now public (all rights reserved, see `LICENSE`), so TVs update without a GitHub token.

### Works offline
- **Weather:** the 16-day forecast is kept on the TV, so the weather still shows when the internet is down, and refreshes as soon as it's back.
- **News:** the last headlines are kept and shown when offline.
- Prayer times, the Adhan, Hijri dates and the Ramadan / Eid countdowns never needed the internet (they're calculated on the TV).
- The Qur'an page suggests downloading the chosen reciter so recitations work without internet.

### Releases
- Each release now has the Ubuntu `.deb` and the Android TV `.apk`, both in `SHA256SUMS`.

## 1.8.1 · 11 November 2026

Fixes.

- **Phone remote:** sending a file to the TV (an update .deb, a photo or video, a backup) failed with an error about "GET". It works again.
- **Jellyfin:** an address copied from the browser (for example `http://192.168.1.10:8096/web/#/home`) pointed YousufOS at the web app instead of the server, so signing in gave "HTTP 404" and Quick Connect showed as unavailable. YousufOS now keeps only the server part of the address, and says so if an address isn't a Jellyfin server. Quick Connect also works with Jellyfin servers older than 10.9.
- **Updates:** the repository is now filled in for you (NotNyxel/YousufOS), so a token is all that's needed. Links like `https://github.com/owner/name` and tokens pasted with spaces or line breaks are cleaned up. Saving the repository or the token checks for updates straight away, and the errors say exactly what's wrong (wrong or expired token, missing Contents permission, private repository without a token).

## 1.8.0 · 11 November 2026

The Ramadan-ready update.

### Qur'an
- A new **Qur'an** page in the sidebar: the 114 surahs, the 30 juz, bookmarks and downloads. The Uthmani text is built in, so reading works without internet.
- Read a surah verse by verse with a translation under each verse, or switch to **Mushaf** view and turn the pages of the Madinah mushaf with ← →.
- Recitation verse by verse from 16 reciters (Mishary Alafasy, Abdul Rahman Al-Sudais, Saud Al-Shuraim, Maher Al-Muaiqly, Al-Husary, Abdul Basit and more), plus English and Urdu translation recitations. The verse being recited is highlighted and the page follows it. The basmala is recited before each surah.
- OK on a verse: play from here, play only this verse, repeat it 3 times, bookmark it, or read its tafsir.
- Recitation keeps playing on other pages (a small chip at the top), and pauses for the Adhan, Live TV, films and apps.
- Downloads: whole reciters or single surahs for listening offline, and any of 118 translations in 48 languages and 6 tafsir for reading offline.
- YousufOS remembers where you stopped reading.

### Ramadan mode
- Turns on by itself when Ramadan begins, or switch it on any time to try it (Settings → Prayer & Adhan).
- Home: the day of Ramadan and a countdown to iftar or to the end of suhoor.
- Suhoor alarm before Fajr (15–90 minutes before), on the TV and on your phones.
- The Maghrib Adhan screen shows the dua for breaking the fast; an "Iftar time" message on your phones.
- Laylat al-Qadr reminders with its dua on the odd nights of the last ten.
- Prayer page: Taraweeh tracker (30 nights) and Qur'an khatm tracker (a juz a day, with "Read juz N").

### Kids profile
- Only the apps you allow, Live TV with children's and Qur'an channels only, games and the Qur'an, and optionally a child's Jellyfin account.
- A daily time limit and a bedtime; when time is up everything stops and a friendly screen appears.
- A 4-digit parent PIN to leave the profile or add 30 minutes. The phone panel can switch it on and off and add time too.

### Sleep timer
- In the sidebar and on the phone: in 15–120 minutes or at the end of what's playing.
- Then stop and turn the screen off, put the laptop to sleep, or just stop playing. A minute before, it offers 15 more minutes.

### Cameras and the doorbell
- A **Cameras** page with live pictures from cameras with a stream address (RTSP, HLS, MJPEG, picture links) or from Home Assistant; OK watches one full screen.
- When the doorbell rings, its camera pops up in a corner with a chime and a message on your phones. Rings come from a Home Assistant entity or from `/api/doorbell` on the TV.
- The phone panel shows camera pictures, puts a camera on the TV and can test the doorbell.

### Server monitor (phone panel)
- A new **Server** tab: each processor core, memory, storage, network speed, temperatures, the busiest programs, Docker containers (start / stop / restart), services and Tailscale.

### Fixes
- Qur'an text in the Amiri font: some letters (like ىٰ) were drawn below the line on the TV. The Ayah of the day card had this too.

## 1.7.1 · 11 November 2026

### Fixes
- Home: with Jellyfin's Continue Watching row showing, the app card at the bottom was pushed off the screen. The clock now gets smaller while the row is there, so everything fits.
- Phone panel: the pairing screen now points to Settings → Phone & Remote (it named a menu that doesn't exist).
- The version shown in Settings and sent to Jellyfin now always matches the installed version.

## 1.7.0 · 11 November 2026

The biggest update so far: YousufOS can now be controlled, updated and backed up from any device in the house.

### Phone & Remote (admin panel)
- A control panel for phones, tablets and computers on the same Wi-Fi at `http://<TV-IP>:8686`. Settings → Phone & Remote shows the address, a QR code and a 6-digit PIN.
- Works as an installable app on iPhone, iPad and Android: Share → Add to Home Screen.
- **Remote:** D-pad, OK, Back, Home, media keys and volume. Type into the TV from your phone keyboard.
- **Watch:** open apps, change Live TV channels, start recordings, cast a YouTube link, video link or photo to the TV.
- **Files:** recordings and Jellyfin downloads, with delete.
- **Settings:** edit YousufOS settings, back up and restore.
- **System:** CPU, memory, disk, temperature and uptime, the activity log, restart or shut down, check for updates.
- Each device pairs once with the PIN. Paired devices can be removed on the TV. Wrong PINs are rate-limited.

### Phone notifications
- Prayer-time notifications on your phones through the free ntfy app (Android and iPhone).
- Optional notification when a recording finishes, and a test button.

### Search
- A new Search page in the sidebar: one search across apps, YouTube, Jellyfin and Live TV channels.
- English and Arabic on-screen keyboard, or type from your phone.

### Live TV
- Picture-in-picture: press X on a channel to keep it playing in a small window. Corner, size and mute are adjustable.
- Record a channel now or schedule a recording. Files go to `~/Videos/YousufOS/Recordings`.

### Jellyfin
- Continue Watching row on Home.
- Profiles: "Who's watching?" with several Jellyfin accounts.
- Downloads: single episodes, films or whole seasons, which play offline when the server is off.
- Wake-on-LAN: wakes the Jellyfin PC automatically when it's unreachable.
- Watch together (Jellyfin SyncPlay): play, pause and seek stay in sync with other devices.

### Morning screen
- At a time and on days you choose: date, prayer times and weather, with an optional chime.

### Updates and backups
- Automatic updates from GitHub releases. The TV checks daily, verifies the download against SHA256SUMS and asks for the Ubuntu password before installing.
- Backup and restore of all settings to the laptop or a USB stick, or from your phone.

### Other
- The admin panel, phone notifications, morning screen, Jellyfin Home row, profile picker, Wake-on-LAN and auto-updates can all be switched on or off.
- 155 new Arabic translations.
- New package dependencies: `ffmpeg` (recording) and `pkexec` (installing updates).

## 1.6.0 · 11 November 2026

### The YousufOS Jellyfin app
- Jellyfin rebuilt in the YousufOS style, made for the remote and the Xbox controller instead of a mouse.
- Sign in with Quick Connect (enter a code on your phone) or a user name and password.
- Home with Continue watching, Next up and Recently added in each library. Categories appear only for libraries you have (films, shows, music and more).
- Film and show pages with seasons, episodes, "More like this", favourites and watched/unwatched.
- Playback in mpv for every format, with resume, audio and subtitle choice, "Skip intro", and progress synced back to the server.
- Music: albums, shuffle and playback inside YousufOS.
- Search across films, shows and music.
- Full Arabic and right-to-left support.
- Jellyfin's own web page is still one switch (or Y on the tile) away.

### Remote navigation in web apps
- The D-pad and remote arrows jump between buttons, posters and links in web apps like Netflix, Shahid and YouTube, with a visible highlight. The left stick still moves a pointer.
- Fixes for Shahid cards, page jumps when scrolling and carousel arrows that only appeared on hover.

## 1.5.0 · 11 November 2026

### Wallpapers from your location
- Photos of your city and the rest of your country from Wikimedia Commons, changing through the day: 3,580 photos covering 250 countries and territories.
- Photo credit shown on screen.
- The built-in UAE photos are used when the location's photos can't load.

### Location and prayer times
- Choose any country, then a city.
- More calculation methods: Moonsighting Committee, Turkey (Diyanet), Tehran, and Singapore / Malaysia / Indonesia.
- A confirmation of the location and calculation method after setting it.

## 1.4.0 · 1 November 2026

### New
- **Browser:** a TV-friendly web browser inside YousufOS with search, quick links, back, forward and reload.
- **On-screen keyboard:** opens when the controller selects a text box in any app (X also opens it), in English and Arabic.
- **Weather:** today's temperature and conditions under the clock.
- **Home layouts:** one large app card (← → to switch) next to the Ayah of the day, with switches for app cards, the Ayah and today's hadith.
- **Servers on your network:** set the Jellyfin and Home Assistant addresses in Settings → Apps.

### Live TV
- More official channels: Al Saudiya, Al Ekhbariya, Sharjah TV, Sharjah 2, CNBC Arabia and Al Jazeera Mubasher.

## 1.3.0 · 1 November 2026

### Apps open inside YousufOS
- Apps now open inside YousufOS: no extra windows, cookie pop-ups accepted automatically, links stay on screen.
- Protected services (Netflix, Shahid and others) open in full-screen Chrome. Each app can be set to open in Chrome, and Y on a tile opens it there once.
- Xbox controller inside apps: left stick pointer, A to click, right stick to scroll, X play/pause, Y fullscreen, LB / RB to skip 10 seconds. The Xbox button or F12 returns to YousufOS.

### New free-to-watch apps
- tabii (TRT), Dubai+ (Awaan), Al Jazeera 360, Weyyak, Plex Free Movies, Viki, NASA+, Red Bull TV, TED and Classic Films (Internet Archive).

### Live TV
- **Official channels** straight from the broadcasters: Makkah (Qur'an TV), Madinah (Sunnah TV), Al Jazeera, Al Jazeera English, Al Arabiya, Al Hadath, Sky News Arabia, Asharq News, France 24 Arabic, DW Arabic and TRT Arabi.
- If the built-in player can't play a channel, mpv takes over automatically.
- Favourites with Y, and clearer messages when a channel is offline or blocked in your country.

### Other
- Controller help screen and on-screen controls guide.
- New package dependencies: `mpv` and audio utilities.

## 1.2.0 · 31 October 2026

### New sections
- **Live TV:** free channel lists from iptv-org (UAE, Saudi, Arabic, Religious, News, Kids, Documentary, Sports), favourites, ▲ ▼ to change channel.
- **Games:** Snake, Blocks, 2048, Memory Match and Tic-Tac-Toe, with best scores.
- **22 languages**, with Arabic, Urdu and Persian switching the whole screen to right-to-left.

### Prayer and reminders
- Choice of Adhan voice: Makkah, Madinah, Sheikh Zayed Mosque, Mishary Alafasy and more, with a special Fajr Adhan.
- The Adhan pauses other media and brings YousufOS to the front.
- Eid takbir with audio during the takbir days, and "Eid Mubarak" on Eid days.
- Istighfar reminders with quiet hours at night.
- Hijri date adjustment and Asr method.

### Look and feel
- 14 themes, including Abyss (AMOLED), Liwa Sands, Oasis Palm, Arabian Gulf, Corniche Sunset, Old Souq and Mint Tea.
- Interface and Qur'an fonts, accent colour, card opacity and blur, wallpaper dimming, interface size and visual-effects level (Performance mode for slower laptops).
- Ambient sound: calm music, rain, ocean, desert wind and desert night generated live, or Qur'an recitation.
- Screensaver: Clock, Prayer Focus or UAE Photography, with OLED drift protection.
- More apps with their real logos, including Apple TV, Anghami, Crunchyroll, Google Photos, Home Assistant, Plex and Quran.com.

### System
- Launch at login, restart, shut down and exit to the Ubuntu desktop.
- Xbox controller support across YousufOS.
- New package dependencies: GStreamer plugins for the built-in video player.

## 1.1.0 · 31 October 2026

- **Ayah of the day** on Home: a Qur'an verse in Arabic with English translation and tafsir.
- **Istighfar reminders:** a gentle reminder to say Astaghfirullah.
- More UAE photo wallpapers.
- New themes: Onyx (AMOLED), Crimson Moon, Desert Khaki, Under the Sea and Cotton Candy.
- Amiri Qur'an font.
- Home screen settings, including pinned apps side by side.
- Netflix and Prime Video open in Google Chrome so protected video plays.

## 1.0.0 · 31 October 2026

The first release.

- Google TV-style Home with a large clock, Gregorian and Hijri date, location, next-prayer countdown and UAE photo wallpapers.
- Prayer page with Fajr, Sunrise, Dhuhr, Asr, Maghrib and Isha, the current prayer highlighted, and countdowns to Ramadan, the Eids, Arafah, Islamic New Year and Ashura.
- Adhan at prayer times with a full-screen notice.
- Today's hadith: 30 short authentic hadith, changing daily.
- News page and app shortcuts (YouTube, Netflix, Prime Video, Shahid, Disney+, OSN+, STARZPLAY, Jellyfin).
- Settings for appearance, backgrounds, location, prayer (UAE Awqaf, Umm Al-Qura, Muslim World League and more), screensaver and system.
- Location detected automatically, or chosen from UAE emirates, Gulf and other cities.
