"""Ensure History settings are reachable without a duplicate navigation row."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1] / "app/src/main/java/uk/co/avocardo"


class HistoryNavigationTest(unittest.TestCase):
    def test_drawer_and_icons_stay_aligned(self):
        source = (ROOT / "MainActivity.java").read_text()
        order = re.search(r'DRAWER_ORDER=\{([^}]+)\}', source).group(1)
        icons = re.search(r'DRAWER_ICONS=\{([^}]+)\}', source).group(1)
        names = re.findall(r'"([^"]+)"', order)
        self.assertEqual(names[:3], ["Welcome", "History", "Monitoring"])
        self.assertNotIn("History settings", names)
        self.assertEqual(len(names), len(re.findall(r'"([^"]+)"', icons)))
        self.assertIn('finishPage("History settings")', source)
        self.assertIn('if(result==HistoryDashboardActivity.RESULT_HISTORY_SETTINGS){showNativePage("History settings");if(tvLayout)restoreTvPageFocus(true);}', source)
        self.assertIn('else if(tvLayout)restoreTvPageFocus(false);', source)

    def test_history_source_dialog_retains_settings(self):
        source = (ROOT / "HistoryDashboardActivity.java").read_text()
        self.assertIn('.setNeutralButton("History settings",(d,w)->{setResult(RESULT_HISTORY_SETTINGS);finish();})', source)

    def test_updates_live_with_diagnostics_and_notification_routes_follow(self):
        source = (ROOT / "MainActivity.java").read_text()
        order = re.search(r'DRAWER_ORDER=\{([^}]+)\}', source).group(1)
        self.assertIn('"Diagnostics & updates"', order)
        self.assertNotIn('"Diagnostics"', order)
        about = source.split('LinearLayout about=root;',1)[1].split('finishPage("About and licences")',1)[0]
        combined = source.split('finishPage("About and licences");',1)[1].split('finishPage("Diagnostics & updates")',1)[0]
        self.assertNotIn("Software updates", about)
        self.assertIn('visibleSection(root,"Software updates")', combined)
        self.assertIn('visibleSection(root,"Diagnostics")', combined)
        for action in ("Check for updates", "Download & install", "Share safe diagnostic report", "Notify me when an update is available"):
            self.assertIn(action, combined)
        self.assertIn('OPEN_UPDATES.equals(getIntent().getAction())?"Diagnostics & updates"', source)
        self.assertIn('OPEN_UPDATES.equals(intent.getAction())){closeDrawer();showNativePage("Diagnostics & updates")', source)
        self.assertIn('if("Diagnostics".equals(destination))destination="Diagnostics & updates"', source)

    def test_tv_focus_isolated_from_touch_and_hidden_pages(self):
        source = (ROOT / "MainActivity.java").read_text()
        self.assertIn('if(tvLayout&&menuButton!=null&&event.getAction()==KeyEvent.ACTION_DOWN)', source)
        self.assertIn('welcomeRefresh.setFocusable(false)', source)
        self.assertIn('welcomeRefresh.setFocusable(true)', source)
        self.assertIn('closeDrawer(false,false);showPage(name);if(tvLayout&&!"History".equals(name))restoreTvPageFocus(true)', source)
        self.assertIn('tvDrawerRightHeld=true;closeDrawer(true,true);', source)
        self.assertIn('if(tvLayout&&restoreFocus)restoreTvPageFocus(fallback);', source)
        self.assertIn('showPage("Welcome");if(tvLayout)restoreTvPageFocus(false);', source)
        restore = source.split('private boolean restoreTvPageFocus(boolean fallback){', 1)[1].split('private View firstTvAction', 1)[0]
        self.assertIn('if(drawerOpen)return false;', restore)
        self.assertIn('inside(remembered,pages.get(currentPage))&&remembered.isShown()', restore)
        self.assertIn('remembered.isEnabled()&&remembered.isFocusable()&&remembered.requestFocus()', restore)
        self.assertIn('return fallback&&focusPageStart();', restore)
        self.assertIn('view.getVisibility()!=View.VISIBLE||!view.isEnabled()', source)
        history = (ROOT / "HistoryDashboardActivity.java").read_text()
        self.assertIn('TivimateReader.isTv(this)?"window.buddyTvNavigation=true;', history)
        self.assertIn('action.setNextFocusDownId(historyBodyId)', history)
        self.assertIn('web.setId(historyBodyId)', history)
        self.assertIn('if(!toolbarActions.isEmpty())web.setNextFocusUpId(toolbarActions.get(0).getId())', history)
        adapter = (ROOT.parents[3] / "assets/history-dashboard/adapter.js").read_text()
        self.assertIn('if(window.buddyTvNavigation===true)', adapter)
        self.assertIn('root.querySelector("dialog[open]")||root', adapter)
        self.assertIn('current?.matches("select,input,textarea,[contenteditable=true]")', adapter)
