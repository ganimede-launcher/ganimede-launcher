# Issue 272 (F-Droid, point D): the store's photos, no checks of the layout. The user's choice (11-12/12): photos of the
# features, each showing something else, so whoever looks learns what Ganimede is; all with the look of the user's backup with
# the horizontal clock, Android in dark mode, the notification panel and the widgets at least 77% opaque. In store order:
# 01 the Home (counts on apps), 02 the Home with the music player, 03 the widget panel with a news feed (the fixture's, made-up
# headlines), 04 the notification panel (two apps), 05 one app's notifications (a swipe right on it: the Chat's only), 06 a
# folder's apps with their notifications, 07 the edit mode (Personalizza, its clock tab), 08 the voice-message player, 09 the
# Ganimede button's pop-up, 10 the app list with its alphabet index, 11 the Home with Arcticons' icons. In en-US only (user 12/12: F-Droid
# shows the en-US photos for every language; LANG272="it-IT en-US" takes the Italian ones too):
# 272-<lang>-NN-<feature>.png, a caption above the screen (shot272), and raw-272-<lang>-NN-<feature>.png as taken, in the
# e2e-shard-0 artifact.
# ONLY=shots272: gh workflow run e2e.yml --ref <branch> --field only=shots272
# Rule 20: from the user's backup with the horizontal clock (*-ganimede-backup-orizzontale.json) only the look and the places
# are kept (LOOK272, its values as they are but panel_alpha, 64 there, raised to the user's 77); every key naming an app, folder,
# shortcut, icon pack, URI or service is dropped, and so are the behaviour-only ones (agenda, suggest, summary, engine, wx_tap,
# fab_double, fab_triple, music_*, contacts_search, swipe_quick_settings) and fab_icon "custom" (the user's own picture).
# Favourites and folders are a neutral set in the shape of the user's column (4 apps, 4 folders, 2 apps, 1 folder; the button's
# pop-up 3 apps): no Google app at all (user 12/12), only free apps from F-Droid installed for the run (FOSS272: Fossify's and
# Fennec, Firefox built for F-Droid, as the browser; each APK pinned by name and sha256, downloaded at run time, never committed,
# uninstalled at the end) and the fixture, renamed Chat with Arcticons' chat glyph; every other app hidden; generic folder names.
# Notifications are made up and only from apps on the Home: the fixture's chat (Anna, a made-up name: two texts and two silent
# voice notes carried by them, in the photo's language) and Fossify Clock's upcoming alarm (Android's SET_ALARM; the emulator's
# modem rang no call on CI, run 48897685172); every other one (Android's keyboard's) is snoozed, and unsnoozed at the end. Weather off (no
# "set up" placeholder); the status bar in demo mode, 24 h, its time as Ganimede's clock.
# Wallpaper (rule 29: no binary in the repo, the image is never committed): downloaded at run time from WALL272_URL, checked
# against WALL272_SHA (sha256), cut to the screen around WALL272_GRAVITY (the neon top stays in view), set by the fixture, the
# default put back at the end.
WALL272_URL='https://images.unsplash.com/photo-1530919424169-4b95f917e937?fm=jpg&q=85&w=2400&fit=max'
WALL272_SHA=4fcebc32ccc202f77ba6d561941429c8a92bcc32617c0eb147fcbfbdfba1295c
WALL272_GRAVITY=center
LOOK272=(int accent -986896 boolean alpha_home false int alpha_size 11 int alpha_tint -986896 int badge_bubble 0 boolean badge_by_count true
  string badge_shape square int blur 8 int blur_home 33 boolean blur_on true int dim 60 int dim_home 35 int event_alpha 0 boolean fab true
  int fab_size 56 string fab_tap popup int fav_gap 1 int folder_alpha 45 int folder_bg 1 int folder_cols 3 int folder_icon 60
  int folder_label 75 string font sans-serif-condensed boolean hide_labels false string icon_color accent string icon_container none
  string icon_fill solid string icon_glyph original int label_scale 80 boolean left_handed false int list_apps_h 70 int m_alpha_x 353
  int m_alpha_y 384 int m_fab_x 312 int m_fab_y 788 boolean m_media_centred true boolean m_placed true int media_alpha 0 int media_bg 0
  int notif_alpha 77 boolean notif_preview false boolean onboarded true int panel_alpha 77 int panel_bg 0 boolean show_battery false
  string text_color light
  int clock_dp 40 int clock_dp_chosen 40 string clock_style horizontal boolean event_preview true int event_size 12 int icon_size 36
  int line_size 12 int m_apps_x 60 int m_apps_y 248 int m_clock_x 88 int m_clock_y 44 int m_event_x 224 int m_event_y 20 int m_line_x 80
  int m_line_y 84 int m_media_x 60 int m_media_y 128 int media_size 12)
# F-Droid's APKs (https://f-droid.org/repo/, /archive/ once a newer one is out) and their sha256, in the column's order: the
# Clock second (its alarm is the panel's second app), the browser fourth. Fennec's is its x86_64 build, the emulator's.
FOSS272="org.fossify.camera_11.apk 116004fd8743f9e47bf25eb9c6049eb77d3f19d59506c3f47513f584c6138435
  org.fossify.clock_10.apk 43cf9f0ec45f1f1ff2df47286622e5b8f3acedaeb07b7f7641b5243dbedca079
  org.fossify.contacts_13.apk 6a89be96b5ec39f5e2b11bd61dc7031f4b88261b324ab13af5743fbc62f0cddb
  org.mozilla.fennec_fdroid_1610010.apk 2ddb331c4475b205234247fd5b344c98e7bb434a90be1bd80477f98442ab02f2
  org.fossify.phone_22.apk d1ad08467034e5138a6e68f03b6e150f0bb010dfcbf490ff3d2bd4822b755728
  org.fossify.filemanager_17.apk ba653eade09420992b7d0168febf2bf2b7c0b5392c0c1199a5c2a752d20dc9f4
  org.fossify.calendar_25.apk 2825816d0a972bd85eb289e556221293fadecfd3179a4a2531bde6f89c6f0238
  org.fossify.gallery_50.apk 2d330eda61579d2ae499bc2accab6e4d6bb77de96d2877ff90e481fac96e1b76"
CLOCK272=org.fossify.clock
foss272() { # FOSS272 downloaded, checked against its sha256, installed with its permissions granted, uninstalled at the end
  local name sha pkg f="$OUT/foss272.apk"
  while read -r name sha; do
    pkg=${name%_*}
    curl -sfL --retry 3 -A "ganimede-e2e/1.0 (store screenshots)" -o "$f" "https://f-droid.org/repo/$name" \
      || curl -sfL --retry 3 -A "ganimede-e2e/1.0 (store screenshots)" -o "$f" "https://f-droid.org/archive/$name" \
      || { ko "$name: download failed"; continue; }
    [ "$(sha256sum "$f" | cut -d' ' -f1)" = "$sha" ] || { ko "$name: not the pinned file (sha256)"; continue; }
    A install -r -g "$f" >/dev/null && defer "A uninstall $pkg" || ko "$name: not installed"
  done <<<"$FOSS272"
  rm -f "$f"
}
CHAT272=$FIX/$FIX.Open # the fixture's launcher entry on the Home, named Chat
pool272() { # POOL272: the installed apps of FOSS272, the first launcher entry of each; HIDDEN272 every other app but the chat
  local comps name sha c; comps=$(launcher_comps); POOL272=()
  while read -r name sha; do c=$(grep -m1 "^${name%_*}/" <<<"$comps") && POOL272+=("$c"); done <<<"$FOSS272"
  # the app list shows only these; a set's items joined as edit_prefs writes its one <string>
  HIDDEN272=$(grep -vxF -e "$CHAT272" $(printf -- '-e %s ' "${POOL272[@]}") <<<"$comps" | awk 'NR > 1 { printf "</string><string>" } { printf "%s", $0 }')
}
apps272() { # apps272 from count: that many of POOL272 (at most all of them) from index from, round the list, as a JSON array's items
  local i n=${#POOL272[@]} out=
  for ((i = 0; i < $2 && i < n; i++)); do out+="${out:+,}\"${POOL272[($1 + i) % n]}\""; done
  echo "$out"
}
folder272() { HOME272+=(string "folder:$1" "{\"name\":\"$2\",\"where\":\"fav\"${5:+,$5},\"apps\":[$3$(apps272 $4)]}"); } # folder272 id name first-items "from count" [look]
home272() { # home272 it|en: HOME272, the neutral favourites and folders as seed's words, the folders named in that language
  local m e fav=; if [ "$1" = it ]; then m=(Strumenti Oggi Lavoro Viaggi Altro); else m=(Tools Today Work Travel More); fi
  HOME272=()
  folder272 a "${m[0]}" "" "3 10" '"cols":4'; folder272 b "${m[1]}" "\"$CHAT272\"," "1 3" '"bg":0' # b: the chat first, its message under it
  folder272 c "${m[2]}" "" "2 5"; folder272 d "${m[3]}" "" "4 4"; folder272 e "${m[4]}" "" "5 3"
  HOME272+=(string folder:button "{\"apps\":[$(apps272 0 3)]}")
  for e in chat 0 1 2 f:a f:b f:c f:d 3 4 f:e; do # the user's column; a missing app leaves its row out
    case $e in chat) fav=$CHAT272 ;; f:*) fav+="&#10;$e" ;; *) [ -z "${POOL272[e]:-}" ] || fav+="&#10;${POOL272[e]}" ;; esac
  done
  HOME272+=(string fav "$fav" set hidden "$HIDDEN272")
  for e in Open Mono TwoTone; do # every fixture entry (the panel names an app by its first): Chat with Arcticons' chat glyph
    HOME272+=(string "rn:$FIX/$FIX.$e" Chat string "icon:$FIX/$FIX.$e" "builtin:arcticons|chat")
  done
}
wall272() { # the wallpaper downloaded, checked, cut to the screen, written into the fixture's files and set by it
  local src="$OUT/wall272-src" w h
  curl -sfL --retry 3 -A "ganimede-e2e/1.0 (store screenshots)" -o "$src" "$WALL272_URL" || { ko "wallpaper: download failed"; return 1; }
  [ "$(sha256sum "$src" | cut -d' ' -f1)" = "$WALL272_SHA" ] || { ko "wallpaper: not the pinned file (sha256)"; rm -f "$src"; return 1; }
  read -r w h <<<"$(A shell wm size | tr -dc '0-9x\n' | tail -1 | tr x ' ')"
  magick "$src" -resize "${w}x$h^" -gravity "$WALL272_GRAVITY" -crop "${w}x$h+0+0" +repage -strip -quality 92 "$OUT/wall272.jpg"; rm -f "$src"
  A shell "run-as $FIX sh -c 'mkdir -p files && cat > files/wall272.jpg'" < "$OUT/wall272.jpg"
  A shell am broadcast -n $FIX/.Wallpaper --es file wall272.jpg | grep -q 'result=-1' && ok "wallpaper set" || ko "wallpaper: the fixture did not set it"
  rm -f "$OUT/wall272.jpg"
}
demo272() { A shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; } # the status bar's demo mode
FONT272="$HERE/../src/main/assets/fonts/Roboto.ttf" # the app's own Roboto (OFL, see README "Fonts")
shot272() { # shot272 name it-caption en-caption: raw-272-<lang>-<name>.png as taken (the bar's time as Ganimede's clock) and
  # 272-<lang>-<name>.png, the store's: F-Droid has no caption field, so the caption is a band above the screen, in that language
  local c=$2; [ "$L272" = en-US ] && c=$3
  demo272 clock -e hhmm "$(A shell date +%H%M | tr -d '\r')"; shot "raw-272-$L272-$1"
  magick \( -background '#0B0B0F' -size $((W - 120))x -font "$FONT272" -fill white -stroke white -strokewidth 1.2 -pointsize 64 \
    -gravity center caption:"$c" -gravity center -extent "${W}x260" \) "$OUT/raw-272-$L272-$1.png" -append "$OUT/272-$L272-$1.png" \
    || ko "$L272: no caption on $1"
}
records272() { A shell dumpsys notification --noredact | tr -d '\r' | grep 'NotificationRecord('; } # the active notifications
# The active notifications' keys but the fixture's and the Clock's. Not "key=0|android|": the keyboard's is posted to all users
others272() { records272 | grep -v -e " pkg=$FIX " -e " pkg=$CLOCK272 " | grep -o ' key=[^ ]*' | cut -d= -f2- | sed 's/:$//' | sort -u; }
noalarm272() { [ -z "$CLOCK272" ] || A shell pm clear "$CLOCK272" >/dev/null; } # the Clock's alarms gone, its notifications with them
alarm272() { # alarm272 label: an alarm 9 minutes ahead (gone before it rings: noalarm272); within 10 minutes Fossify Clock posts its
  # "upcoming alarm" at once (UpcomingAlarmReceiver: clearable, unlike a timer's), in $L272
  [ -n "$CLOCK272" ] || { ko "$L272: no Clock app for the alarm"; return 1; }
  local t; noalarm272; A shell cmd locale set-app-locales "$CLOCK272" --locales "$L272"
  A shell pm grant "$CLOCK272" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 # pm clear may have taken it
  t=$(A shell date +%H:%M | tr -d '\r'); t=$(((10#${t%:*} * 60 + 10#${t#*:} + 9) % 1440))
  A shell am start -n "$CLOCK272/.activities.SplashActivity" -a android.intent.action.SET_ALARM --ei android.intent.extra.alarm.HOUR $((t / 60)) \
    --ei android.intent.extra.alarm.MINUTES $((t % 60)) --es android.intent.extra.alarm.MESSAGE "'$1'" \
    --ez android.intent.extra.alarm.SKIP_UI true >/dev/null 2>&1
  wait_until 20 eval 'records272 | grep -q " pkg=$CLOCK272 "' || ko "$L272: no upcoming alarm listed"
  A shell input keyevent KEYCODE_HOME; rm -f "$SCR"
}
quiet272() { # every other app's notification but the Clock's (the emulator's keyboard: "AT Translated Set 2 keyboard configured") snoozed for the run
  local k
  for k in $(others272); do # quoted: the key holds |; unsnoozed at the end
    A shell "cmd notification snooze --for 3600000 '$k'" >/dev/null; defer "A shell \"cmd notification unsnooze '$k'\""
  done
  [ -z "$(others272)" ] && ok "$L272: only the Chat's and the Clock's notifications" || ko "$L272: other notifications stay: $(others272 | paste -sd' ')"
}
chat272() { A shell dumpsys notification | grep -q "|$FIX|1|"; } # the fixture's chat is listed
panel272() { # panel272 menu-notifications: the panel of all notifications open, Anna's chat in it, at rest
  home_menu "$1" && tapid menu_notifications "$L272 notifications" && wait_until 10 eval 'rcx notification_panel >/dev/null' \
    && wait_until 10 eval 'cx Anna >/dev/null' && wait_until 10 settled
}
grouped272() { dump | grep -o "resource-id=\"$PK:id/notification_app_name\"" | wc -l | tr -d " "; } # how many apps the open panel groups (-o: the dump is one line, grep -c counted 1)
pick272() { # pick272 row: the widget picker dragged up inside its list until that row shows (sorted by name: in en-US it is
  # below the fold), then tapped
  local n b
  for n in 1 2 3 4 5 6 7 8; do
    _tb "$1" && { tapn "$1" 0; return; }
    b=$(dump | grep -o "resource-id=\"$PK:id/widget_picker_list\"[^>]*bounds=\"[^\"]*\"" | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' \
      | tr -d '[' | tr ']' ' ' | tr ',' ' ')
    [ -n "$b" ] || break
    set -- "$1" $b # $2 $3 $4 $5: the list's left, top, right, bottom
    A shell input swipe $((($2 + $4) / 2)) $(($5 - 100)) $((($2 + $4) / 2)) $(($3 + 100)) 600; wait_until 10 settled
  done
  ko "$L272: no “$1” in the widget picker"; return 1
}
widgets272() { # widgets272 it|en: the widget panel (a swipe left on the Home), the fixture's feed added by its + and the picker,
  # then as tall as the page, the height a user gives it pulling its handle to the bottom (the panel's own is shorter: run 48901537522)
  local stack
  A shell am broadcast -n $FIX/.FeedWidget --ez english "$([ "$1" = en ] && echo true || echo false)" >/dev/null # the feed's language
  if openw272 && tapid widget_panel_add "$L272 widgets" && wait_until 10 eval 'rcx widget_picker_list >/dev/null' \
    && pick272 "Fixture · Feed" && wait_until 15 eval 'rcx widget_panel_widget >/dev/null'; then
    stack=$(pref stack); close272 widget_panel
    setp string stack "${stack%%[:,|]*}:2000" # more than any page: WidgetPages.shownHeight cuts it to the page, as the handle stops there
    if openw272 && wait_until 15 eval 'rcx widget_panel_widget >/dev/null' && wait_until 10 settled; then
      whole272 && ok "$L272: the feed's last entry is whole" || ko "$L272: the feed's last entry is cut (or not in the dump)"
      shot272 03-widgets "I widget in un pannello a parte" "Widgets in their own panel"
    else ko "$L272: the widget panel did not open again with the feed"; fi
  else ko "$L272: the feed did not reach the widget panel"; fi
  close272 widget_panel
}
openw272() { A shell input swipe $((W * 3 / 4)) "$FREE_Y" $((W / 4)) "$FREE_Y" 200; wait_until 10 eval 'rcx widget_panel >/dev/null'; }
idb272() { # idb272 package:id/name: that view's bounds in the dump, "left top right bottom" (what is on screen of it)
  dump | grep -o "resource-id=\"$1\"[^>]*bounds=\"[^\"]*\"" | head -1 | grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' | tr -d '[' \
    | tr ']' ' ' | tr ',' ' '
}
whole272() { # the feed's last date whole: as tall as its first (a cut view's bounds are only its visible part), inside the widget
  local first last host
  first=$(idb272 "$FIX:id/feed_date_1"); last=$(idb272 "$FIX:id/feed_date_5"); host=$(idb272 "$PK:id/widget_panel_widget")
  [ -n "$first" ] && [ -n "$last" ] && [ -n "$host" ] || return 1
  set -- $first $last $host # $1-$4 the first date, $5-$8 the last, $9-${12} the widget
  [ $(($8 - $6)) -eq $(($4 - $2)) ] && [ "$8" -le "${12}" ] && [ "$6" -ge "${10}" ]
}
top272() { # the open app list pulled down to its top (the letter tapped scrolled it): drags held before the release, as a
  # fling at the top closes the list (08-alphabet); done when the screen stops changing
  local n prev= now
  for n in 1 2 3 4; do
    A shell "input motionevent DOWN $((W / 2)) $((H * 3 / 10)); input motionevent MOVE $((W / 2)) $((H * 8 / 10)); sleep 0.3; input motionevent UP $((W / 2)) $((H * 8 / 10))"
    wait_until 10 settled; now=$(screen | md5sum)
    [ "$now" = "$prev" ] && return 0; prev=$now
  done
}
close272() { A shell input keyevent KEYCODE_BACK; wait_until 10 eval "! rcx $1 >/dev/null"; wait_until 10 settled; } # close272 id: Back until that view is gone
photos272() { # photos272 it-IT|en-US contacts-name menu-settings menu-notifications: the store's photos in that language
  local l=${1%-*} p x y
  L272=$1; home272 "$l"
  A shell cmd locale set-app-locales $PK --locales "$1" # the apps' names come from Ganimede's own locale (system stays en-US)
  A shell am force-stop $FIX # the last language's music session and chat go
  seed "${LOOK272[@]}" string lang "$l" boolean show_weather false "${HOME272[@]}"; wait_until 10 settled
  notif_on
  A shell am broadcast -n $FIX/.Post --ei id 1 --es shape store --ez quiet true --ez english "$([ "$l" = en ] && echo true || echo false)" >/dev/null
  wait_until 20 chat272 || ko "$1: the fixture's chat is not listed"
  alarm272 "$([ "$l" = en ] && echo Workout || echo Allenamento)"; quiet272 # after the chat and the alarm: the keyboard's is posted again when the locale changes, a snoozed key stays snoozed
  A shell input keyevent KEYCODE_HOME; rm -f "$SCR"; wait_until 10 settled
  has "$2" && ok "$1: the apps are named in that language ($2)" || ko "$1: no app named “$2” on the Home: names not in $1"
  shot272 01-home "Orologio e app preferite" "Clock and favourite apps"
  A shell am broadcast -n $FIX/.Media --es title "'$([ "$l" = en ] && echo 'City lights' || echo 'Luci della città')'" --es artist "'Nora Vale'" \
    --ez art true >/dev/null # made-up song; quoted for the device's shell
  wait_until 15 eval 'rcx media_title >/dev/null' || ko "$1: no music player on the Home"
  wait_until 10 settled; shot272 02-home-music "Il player musicale sulla Home" "The music player on the Home screen"
  widgets272 "$l"
  if panel272 "$4"; then
    rcx voice_player_button >/dev/null && ok "$1: a voice message to play in the panel" || ko "$1: no voice player in the panel"
    [ "$(grouped272)" = 2 ] && ok "$1: the panel holds two apps, the Chat and the Clock" || ko "$1: the panel holds $(grouped272) apps, not 2"
    shot272 04-notifications "Tutte le notifiche in un pannello" "All notifications in one panel"
    hold $(cx Anna); rm -f "$SCR" # the message opened on its own: its voice notes, playable
    wait_until 10 eval 'rcx notification_detail >/dev/null' && wait_until 10 settled && shot272 08-voice "Vocali da ascoltare senza aprire la chat" "Voice messages without opening the chat" \
      || ko "$1: the long press on Anna's chat opened no message"
    close272 notification_detail; close272 notification_panel
  else ko "$1: the notification panel did not open with Anna's chat"; fi
  if p=$(cx Chat); then # one app's notifications: a swipe right on its favourite
    read -r x y <<<"$p"
    A shell input swipe "$x" "$y" $((x + $(dp 160))) "$y" 250
    wait_until 10 eval 'rcx notification_panel >/dev/null' && wait_until 10 eval 'cx Anna >/dev/null' && wait_until 10 settled \
      && shot272 05-app-notifications "Notifiche di una sola app" "One app's notifications" || ko "$1: a swipe right on Chat opened no notifications"
    [ "$(grouped272)" = 1 ] && ok "$1: the Chat's panel holds its own only" || ko "$1: the Chat's panel holds $(grouped272) apps, not 1"
    close272 notification_panel
  else ko "$1: no Chat on the Home"; fi
  if p=$(cx "$([ "$l" = en ] && echo Today || echo Oggi)"); then # a folder: its apps with their latest notification
    A shell input tap $p
    wait_until 10 eval 'rcx folder_card >/dev/null' && wait_until 10 settled && shot272 06-folder-notifications "Contatori di notifiche nelle cartelle" "Notification badges in folders" \
      || ko "$1: the folder did not open"
    close272 folder_card
  else ko "$1: no folder with the chat on the Home"; fi
  if p=$(rcx ganimede_button); then
    A shell input tap $p
    wait_until 10 eval 'rcx folder_card >/dev/null' && wait_until 10 settled && shot272 09-button "Il pulsante Ganimede e le sue app" "The Ganimede button and its apps" || ko "$1: the button's pop-up did not open"
    close272 folder_card
  else ko "$1: no ganimede_button on the Home"; fi
  if pg_settings "$3" && tapid settings_customize "$1 edit mode" && wait_until 10 eval 'rcx preview_clock_mark >/dev/null' \
    && tabin settings_brick_clock && wait_until 10 eval 'rcx magnet_handle >/dev/null'; then
    wait_until 10 settled; shot272 07-edit-mode "Modifica tutto con un tocco" "Edit everything with a tap"
  else ko "$1: Personalizza's clock tab did not open"; fi
  A shell input keyevent KEYCODE_HOME; rm -f "$SCR"
  # the app list browsed (a letter tapped, unlike swipe-to-search: no keyboard), the chat and the call gone so no row shows a message
  A shell am broadcast -n $FIX/.Post --ez cancelAll true >/dev/null; noalarm272; setp boolean alpha_home true; wait_until 10 settled
  # home_alphabet is full screen, its letters only a 58 dp column on the edge (08-alphabet): at 70% of the height, below the
  # top's ☆ (which goes Home), a letter (Wave.index takes the last one below them), clear of the button
  A shell input tap $((W - $(dp 29))) $((H * 7 / 10))
  wait_until 10 eval 'focus && rcx app_list >/dev/null' && wait_until 10 settled && top272 && focus && ! kbd && shot272 10-app-list "Tutte le app dalla A alla Z" "All apps from A to Z" \
    || ko "$1: Ganimede's app list did not open without the keyboard"
  A shell input keyevent KEYCODE_HOME; rm -f "$SCR"
  setp string icon_pack "$BUILTIN" boolean alpha_home false; notif_on; wait_until 10 settled; shot272 11-arcticons "Icone Arcticons incluse" "Arcticons icons included"
  A shell am force-stop $FIX
}

step "Issue 272 photos: the store's eleven photos of the features, in ${LANG272:-en-US}"
setting global sysui_demo_allowed 1 || return 0
setting system time_12_24 24 # the bar's clock as Ganimede's: 17:46, not 5:46
icons_fixture; A shell pm grant $FIX android.permission.POST_NOTIFICATIONS
A shell appwidget grantbind --package $PK >/dev/null; defer "A shell appwidget revokebind --package $PK" # the feed binds with no dialog
defer "A shell am broadcast -n $FIX/.Post --ez cancelAll true"; defer "A shell am broadcast -n $FIX/.Wallpaper --ez clear true"
wall272
foss272; pool272
[ ${#POOL272[@]} -eq 8 ] && ok "F-Droid's apps for the column: ${POOL272[*]}" || ko "not all 8 F-Droid apps for the column: ${POOL272[*]}"
demo272 enter; defer "A shell am broadcast -a com.android.systemui.demo -e command exit"
demo272 battery -e level 100 -e plugged false; demo272 notifications -e visible false
demo272 network -e wifi show -e level 4 -e fully true # Wi-Fi full, no "!" (one broadcast per network: level is per broadcast)
demo272 network -e mobile show -e datatype none -e level 4
defer "A shell cmd locale set-app-locales $PK --locales \"''\""
defer noalarm272
night272=$(A shell cmd uimode night | tr -d '\r' | awk '{print $NF}'); defer "A shell cmd uimode night ${night272:-auto}"
A shell cmd uimode night yes >/dev/null # the user's phone is dark: the panel, the pop-ups and Personalizza too
for l in ${LANG272:-en-US}; do # each language's words for one app on its Home (Contacts), the home menu's row and its notifications row
  case $l in
    it-IT) photos272 it-IT Contatti "Impostazioni Ganimede" Notifiche ;;
    en-US) photos272 en-US Contacts "Ganimede settings" Notifications ;;
    *) ko "LANG272: no words for $l (it-IT, en-US)" ;;
  esac
done
for l in ${LANG272:-en-US}; do
  for s in 01-home 02-home-music 03-widgets 04-notifications 05-app-notifications 06-folder-notifications 07-edit-mode 08-voice \
    09-button 10-app-list 11-arcticons; do
    [ -s "$OUT/272-$l-$s.png" ] && ok "photo 272-$l-$s.png taken" || ko "no photo 272-$l-$s.png"
  done
done
