emu_only "backup: writes a file to Downloads and replaces the settings" || return 0
# Backup & restore through the system file picker (DocumentsUI): the file is written to Downloads, restoring it brings a
# changed setting back, this phone's own state (stack, wx) survives. A file that is not a backup changes nothing:
# SettingsPagesFlow#aBrokenBackupFromTheWizardsFirstStepChangesNothing (issue 204).
BK=/sdcard/Download/ganimede-backup.json
backup_page() { # home screen → Settings → Backup & restore
  A shell input keyevent KEYCODE_HOME; wait_until 5 focus
  home_menu; tap "Impostazioni Ganimede" # not pg_settings: Settings may come back on a sub-page
  wait_until 5 has "Personalizza"; wait_until 5 settled # a swipe sent while the page still opens is lost
  A shell input swipe 150 2120 150 600 300 # one long scroll near the end of the list, as for “App nascoste”
  tapn "Backup e ripristino" 6
  wait_until 5 has "Crea un backup"
}
restore_file() { # restore_file name: Settings → Restore → pick the file → confirm
  { has "Ripristina un backup" && settled; } || backup_page # already on the page (a refused file leaves it there): no second trip
  tap "Ripristina un backup"
  pick_file "$1" || return 1
  wait_until 8 has "Ripristinare il backup?" || { ko "no confirmation dialog for $1"; return 1; }
  tap "Ripristina"
}
WX='{}' # no & or quotes: seed pastes the value through sed into the XML
FOLDER_X='{"name":"F","where":"fav","apps":[],"widgets":[7],"bg":-2093040,"alpha":73,"cols":4}' # widget ids stay local; look travels
gap_back() { [ "$(pref fav_gap)" = 12 ]; }
filed() { A shell "test -s $BK"; }
export_backup() { # the phone's state, then the Save picker writes the file to Downloads
  seed int fav_gap 12 string stack "101,102" string wx "$WX" string folder:x "$FOLDER_X"
  state_unchanged && ok "precondition: stack and wx are on the phone" || ko "precondition: stack='$(pref stack)' wx='$(live_pref wx)'"
  A shell rm -f "$BK"
  backup_page
  tap "Crea un backup"
  wait_until 10 has "SAVE" && ok "the file picker opened in save mode" || ko "the Save picker did not open"
  shot 40-backup-save
  tap "SAVE"
  wait_until 10 filed && ok "ganimede-backup.json exists in Downloads" || ko "no $BK after Save"
  wait_until 5 has "Backup e ripristino" || ko "did not return to the backup page"
}
need_backup() { filed || export_backup; } # the steps that restore a file start from it, whichever step ran before
state_unchanged() { # this phone's own state is still what seed put there (the weather in the small file, issue 222)
  [ "$(pref stack)" = "101,102" ] && [ "$(live_pref wx)" = "$WX" ]
}

step "Backup: export writes a file to Downloads"
export_backup
json=$(A shell cat $BK)
echo "$json" | grep -q '"app": "ganimede-launcher"' && ok "the file says it is a Ganimede backup" || ko "no app marker in the file"
# stack/wx staying off the file and folders travelling: BackupTest.testPanelWidgetsAndWeatherStayOffTheBackupAndFoldersAreReplaced
echo "$json" | tr -d ' \n' | grep -q '"fav_gap":{"t":"i","v":12}' && ok "the file holds fav_gap = 12" || ko "fav_gap missing from the file"
[[ $json == *'\"bg\":-2093040'* && $json == *'\"alpha\":73'* && $json == *'\"cols\":4'* ]] \
  && ok "the file holds the folder's exact bg, alpha and cols overrides" || ko "folder look missing from the file"
# No widget id in the file (issue 005), now that it holds "panel_widgets" and folders' "providers" (issue 274, rule 27):
# BackupTest.testTheUsersRealHomeKeepsItsWidgetsThroughAFile and BackupWidgetRestoreFlow#theFileHoldsProvidersNeverWidgetIds

step "Backup: restore brings the changed setting back, keeps this phone's state"
need_backup
seed int fav_gap 20 string stack "101,102" string wx "$WX" string folder:x '{"name":"Changed","where":"fav","apps":[],"bg":-7686920,"alpha":12,"cols":2}'
[ "$(pref fav_gap)" = 20 ] && ok "changed fav_gap to 20" || ko "fav_gap = $(pref fav_gap)"
changed_folder_look() { local f; f=$(pref folder:x | sed 's/&quot;/"/g'); [[ $f == *'"bg":-7686920'* && $f == *'"alpha":12'* && $f == *'"cols":2'* ]]; }
changed_folder_look && ok "changed all three folder look values before restore" || ko "changed folder:x = $(pref folder:x)"
restore_file ganimede-backup.json
wait_until 10 gap_back && ok "fav_gap is 12 again" || ko "restore left fav_gap = $(pref fav_gap)"
shot 41-backup-restored
restored_folder_look() { local f; f=$(pref folder:x | sed 's/&quot;/"/g'); [[ $f == *'"bg":-2093040'* && $f == *'"alpha":73'* && $f == *'"cols":4'* ]]; }
wait_until 10 restored_folder_look && ok "restore returns the folder's exact bg, alpha and cols overrides" \
  || ko "restored folder:x = $(pref folder:x)"
# A file with "panel_widgets" replaces the panel (issue 274, point 4), the weather stays (rule 27): BackupTest.
# testAnOldFileWithoutPanelWidgetsKeepsThePhonesPanel, testThisPhonesOwnStateSurvivesARestore
[ "$(A exec-out run-as $PK cat shared_prefs/ganimede.xml | grep -c 'name="onboarded" value="true"')" = 1 ] && ok "still onboarded" || ko "onboarded lost"

# "Backup: restore from the first wizard step", with and without a rotation while the picker is open, became (issue 274,
# rule 27) SettingsOpenTest.testARestoreFromTheWizardGoesOnToTheHomeStepOrEnds and BackupWizardRestoreFlow: the
# "Backup ripristinato" window now comes first, over the step (Specifica point 8).

A shell rm -f $BK
