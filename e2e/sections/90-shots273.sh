# Issue 273, G1/G2: photos only; SuggestionsSettingsFlow, SuggestionsSearchFlow, PhotoEngineFlow and PhotoSearchFlow check behaviour.
# ONLY=shots273: gh workflow run e2e.yml --ref lot273 --field only=shots273 --field legacy=<local main>
# IT and EN, both themes, default engine: before = local main's page and pizza search; after = missing plugin,
# download sheet, foreign signature, confirmation, enabled page and pizza's eight suggestions below my Wikipedia search.
# G2 against genera-suggestions-ui.py pages 1/3/5: photo engine row, four choices (None first), photo consent, meteo with camera.
LINKS273='[{"name":"Wikipedia","uri":"https://en.wikipedia.org/wiki/%s"}]'
page273() { # page273 language menu-row [prefs...]: a fresh search settings page, with the default engine
  local language="$1" menu="$2"; shift 2
  seed string lang "$language" int accent -5712270 string custom_shortcuts "$LINKS273" "$@"
  pg_settings "$menu" && tapid settings_search "273-$language" \
    && wait_until 10 eval 'rcx settings_shortcuts >/dev/null' && wait_until 10 settled
}
search273() { # search273 prefix [query]: keyboard closed, suggestions visible when the plugin is enabled
  A shell input keyevent KEYCODE_HOME; rm -f "$SCR"; wait_until 10 focus
  A shell input swipe $((W / 2)) "$FREE_Y" $((W / 2)) 600 200
  wait_until 10 eval 'rcx app_search >/dev/null' && tapid app_search "273-$1" && typ "${2:-pizza}" || return 1
  A shell input keyevent KEYCODE_BACK; rm -f "$SCR"; wait_until 10 eval 'focus && ! kbd'
  if [[ "$1" == *after* ]]; then
    wait_until 10 eval 'rcx web_suggestion >/dev/null' || return 1
  fi
  if [[ "$1" == *after-photo ]]; then
    wait_until 10 eval 'rcx search_camera >/dev/null' || return 1
  fi
  wait_until 10 settled; shot "$1-search"
}
reveal273() { # reveal273 id: scroll only to frame a photo, using the same bounded steps as tapid without the tap
  local n
  for n in 0 1 2 3; do
    rcx "$1" >/dev/null && return 0
    [ "$n" -lt 3 ] && { _scroll; wait_until 10 settled; }
  done
  return 1
}
photo273() { # photo273 language menu-row prefix: the approved photo page and camera, in the current theme
  local prefix="$3"
  page273 "$1" "$2" boolean web_suggestions true string photo_engine None \
    && reveal273 settings_suggestions_uninstall \
    && wait_until 10 eval 'rcx settings_photo_engine >/dev/null' && wait_until 10 settled \
    || { ko "$prefix: photo engine row did not appear"; return 1; }
  shot "$prefix-after-photo-row"
  tapid settings_photo_engine "$prefix" && wait_until 10 has "TinEye" && wait_until 10 settled \
    || { ko "$prefix: photo engine page did not open"; return 1; }
  shot "$prefix-after-photo-page"
  tap Bing && wait_until 10 eval 'rcx ask_positive >/dev/null' && wait_until 10 settled \
    || { ko "$prefix: photo confirmation did not open"; return 1; }
  shot "$prefix-after-photo-confirm"
  tapid ask_positive "$prefix photo confirmation" && wait_until 10 eval '! rcx ask_positive >/dev/null' \
    && wait_until 10 settled || { ko "$prefix: photo confirmation did not close"; return 1; }
  search273 "$prefix-after-photo" meteo || { ko "$prefix: camera did not appear in the capsule"; return 1; }
}
photos273() { # photos273 language menu-row day|night
  local prefix="273-$1-$3" legacy="$HERE/legacy/ganimede-main.apk"
  suggestions_install absent || return 1
  [ -f "$legacy" ] || { ko "273: no local main APK for the before photos"; return 1; }
  A install -r -d "$legacy" >/dev/null || return 1
  page273 "$1" "$2" || { ko "$prefix: before page did not open"; return 1; }
  shot "$prefix-before-settings"
  search273 "$prefix-before" || ko "$prefix: before search did not open"
  A install -r -d "$APK" >/dev/null || return 1
  page273 "$1" "$2" || { ko "$prefix: page without plugin did not open"; return 1; }
  shot "$prefix-after-missing"
  tap Suggestions && wait_until 10 eval 'rcx settings_suggestions_github >/dev/null' && wait_until 10 settled \
    || { ko "$prefix: download sheet did not open"; return 1; }
  shot "$prefix-after-download"
  suggestions_install foreign || { ko "$prefix: foreign plugin not installed"; return 1; }
  page273 "$1" "$2" && tap Suggestions && wait_until 10 eval 'rcx ask_negative >/dev/null' && wait_until 10 settled \
    || { ko "$prefix: signature error did not open"; return 1; }
  shot "$prefix-after-signature"
  suggestions_install debug || { ko "$prefix: signed plugin not installed"; return 1; }
  page273 "$1" "$2" && tap Suggestions && wait_until 10 eval 'rcx ask_positive >/dev/null' && wait_until 10 settled \
    || { ko "$prefix: confirmation did not open"; return 1; }
  shot "$prefix-after-confirm"
  tapid ask_positive "273 confirmation" && wait_until 10 eval '! rcx ask_positive >/dev/null' && wait_until 10 settled \
    || { ko "$prefix: confirmation did not close"; return 1; }
  shot "$prefix-after-settings"
  search273 "$prefix-after" || ko "$prefix: suggestions did not reach the search"
  photo273 "$1" "$2" "$prefix" || return 1
  for name in before-settings before-search after-missing after-download after-signature after-confirm after-settings after-search \
    after-photo-row after-photo-page after-photo-confirm after-photo-search; do
    [ -s "$OUT/$prefix-$name.png" ] && ok "photo $prefix-$name.png taken" || ko "no photo $prefix-$name.png"
  done
}

step "Issue 273 photos: Suggestions and photo search in IT and EN, before and after, in both themes"
was273=$(A shell cmd uimode night | tr -d '\r' | awk '{print $NF}'); defer "A shell cmd uimode night ${was273:-auto}"
for theme273 in day night; do
  A shell cmd uimode night "$([ "$theme273" = night ] && echo yes || echo no)"; rm -f "$SCR"
  photos273 it "Impostazioni Ganimede" "$theme273"
  photos273 en "Ganimede settings" "$theme273"
done
suggestions_install absent
