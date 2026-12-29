# Live presentation label keys

The existing screen and navigation actions are unchanged. The host delivers a validated key → locale → text map. Only the keys below target existing static labels; unknown keys are ignored. An empty map restores or retains the original localized UI.

Locale selection uses the actual UI configuration (pt/en/es when supplied), then an explicit `default` translation, otherwise the original label. There is no forced language.

Every key has a local UTF-16 length cap. Native TextViews additionally require the replacement to fit the existing text height and line count. A wrap-content label may use spare measured width in a vertical LinearLayout, a horizontal LinearLayout after reserving every visible sibling’s measured width and margins, or a single-child FrameLayout, within its maxWidth/maxEms. Other geometry uses its measured width conservatively. Before first layout, and for values that cannot fit, the original appears. Fonts, ellipsis, layout params, actions and dynamic data are not modified. Compose picker labels use bounded text.

Example catalogue entry (the default production catalogue remains empty):

```json
{"schemaVersion":1,"labels":{"home.title":{"pt":"Novo","en":"New","es":"Nuevo"},"nav.home":{"pt":"Início"}}}
```

## Explicit keys

| Key | Maximum length | Existing target | Original fallback |
|---|---:|---|---|
| `gamelab.badge` | 18 | `activity_ff_game_lab.xml:live_activity_ff_game_lab_gl_chip_test` | `gl_chip_test` |
| `gamelab.device.title` | 32 | `activity_ff_game_lab.xml:live_activity_ff_game_lab_gl_this_screen` | `gl_this_screen` |
| `gamelab.test.ghost.hint` | 80 | `GameLab static ghost row` | `original hint resource` |
| `gamelab.test.ghost.title` | 36 | `GameLab static ghost row` | `original title resource` |
| `gamelab.test.grid.hint` | 80 | `GameLab static grid row` | `original hint resource` |
| `gamelab.test.grid.title` | 36 | `GameLab static grid row` | `original title resource` |
| `gamelab.test.jit.hint` | 80 | `GameLab static jit row` | `original hint resource` |
| `gamelab.test.jit.title` | 36 | `GameLab static jit row` | `original title resource` |
| `gamelab.test.multi.hint` | 80 | `GameLab static multi row` | `original hint resource` |
| `gamelab.test.multi.title` | 36 | `GameLab static multi row` | `original title resource` |
| `gamelab.test.samp.hint` | 80 | `GameLab static samp row` | `original hint resource` |
| `gamelab.test.samp.title` | 36 | `GameLab static samp row` | `original title resource` |
| `gamelab.tests.hint` | 80 | `activity_ff_game_lab.xml:live_activity_ff_game_lab_ff_test_hint` | `ff_test_hint` |
| `gamelab.tests.title` | 36 | `activity_ff_game_lab.xml:live_activity_ff_game_lab_gl_screen_tests` | `gl_screen_tests` |
| `gamelab.title` | 32 | `activity_ff_game_lab.xml:live_activity_ff_game_lab_gl_title` | `gl_title` |
| `gamespace.battery.charger` | 24 | `gs_page_batt.xml:live_gs_page_batt_gs_fc_charger_label` | `gs_fc_charger_label` |
| `gamespace.battery.fast_charge` | 28 | `gs_page_batt.xml:live_gs_page_batt_gs_fast_charge` | `gs_fast_charge` |
| `gamespace.battery.protocol` | 24 | `gs_page_batt.xml:live_gs_page_batt_gs_fc_proto_label` | `gs_fc_proto_label` |
| `gamespace.battery.saver` | 28 | `gs_page_batt.xml:live_gs_page_batt_gs_batt_saver` | `gs_batt_saver` |
| `gamespace.battery.saver_note` | 80 | `gs_page_batt.xml:live_gs_page_batt_gs_batt_saver_note` | `gs_batt_saver_note` |
| `gamespace.battery.title` | 36 | `gs_page_batt.xml:live_gs_page_batt_gs_title_batt` | `gs_title_batt` |
| `gamespace.eyebrow` | 24 | `activity_game_space.xml:live_activity_game_space_gs_eyebrow`, `gs_page_perf.xml:live_gs_page_perf_gs_eyebrow`, `gs_page_batt.xml:live_gs_page_batt_gs_eyebrow`, `gs_page_gfx.xml:live_gs_page_gfx_gs_eyebrow` | `gs_eyebrow` |
| `gamespace.game.title` | 36 | `activity_game_space.xml:live_activity_game_space_gs_title_game` | `gs_title_game` |
| `gamespace.graphics.color_mode` | 28 | `gs_page_gfx.xml:live_gs_page_gfx_gs_color_mode` | `gs_color_mode` |
| `gamespace.graphics.driver` | 28 | `gs_page_gfx.xml:live_gs_page_gfx_gs_gfx_driver` | `gs_gfx_driver` |
| `gamespace.graphics.fixed_performance` | 32 | `gs_page_gfx.xml:live_gs_page_gfx_gs_fixed_perf` | `gs_fixed_perf` |
| `gamespace.graphics.fixed_performance.subtitle` | 80 | `gs_page_gfx.xml:live_gs_page_gfx_gs_fixed_perf_sub` | `gs_fixed_perf_sub` |
| `gamespace.graphics.fps_limit` | 28 | `gs_page_gfx.xml:live_gs_page_gfx_gs_fps_limit` | `gs_fps_limit` |
| `gamespace.graphics.game_mode` | 28 | `gs_page_gfx.xml:live_gs_page_gfx_gs_game_mode` | `gs_game_mode` |
| `gamespace.graphics.per_game` | 32 | `gs_page_gfx.xml:live_gs_page_gfx_gs_gfx_per_game` | `gs_gfx_per_game` |
| `gamespace.graphics.performance_section` | 32 | `gs_page_gfx.xml:live_gs_page_gfx_gs_label_performance` | `gs_label_performance` |
| `gamespace.graphics.refresh_rate` | 32 | `gs_page_gfx.xml:live_gs_page_gfx_gs_refresh_rate` | `gs_refresh_rate` |
| `gamespace.graphics.section` | 32 | `gs_page_gfx.xml:live_gs_page_gfx_gs_label_graphics` | `gs_label_graphics` |
| `gamespace.graphics.title` | 36 | `gs_page_gfx.xml:live_gs_page_gfx_gs_title_gfx` | `gs_title_gfx` |
| `gamespace.performance.clean_ram` | 28 | `gs_page_perf.xml:live_gs_page_perf_gs_clean_ram` | `gs_clean_ram` |
| `gamespace.performance.footer` | 80 | `gs_page_perf.xml:live_gs_page_perf_gs_apps_footer` | `gs_apps_footer` |
| `gamespace.performance.graph.history` | 20 | `gs_page_perf.xml:live_gs_page_perf_gs_graph_60s` | `gs_graph_60s` |
| `gamespace.performance.graph.now` | 20 | `gs_page_perf.xml:live_gs_page_perf_gs_graph_now` | `gs_graph_now` |
| `gamespace.performance.heavy_apps` | 32 | `gs_page_perf.xml:live_gs_page_perf_gs_heavy_apps` | `gs_heavy_apps` |
| `gamespace.performance.title` | 36 | `gs_page_perf.xml:live_gs_page_perf_gs_title_perf` | `gs_title_perf` |
| `home.game_space.enter` | 20 | `fragment_home.xml:live_fragment_home_hm_gs_enter` | `hm_gs_enter` |
| `home.game_space.title` | 28 | `fragment_home.xml:live_fragment_home_hm_gs_name` | `hm_gs_name` |
| `home.last_played` | 24 | `fragment_home.xml:live_fragment_home_hm_last_played` | `hm_last_played` |
| `home.library.add` | 16 | `fragment_home.xml:home_add_label` | `hm_add` |
| `home.library.add_game` | 24 | `fragment_home.xml:live_fragment_home_hm_add_game` | `hm_add_game` |
| `home.library.empty.subtitle` | 80 | `fragment_home.xml:live_fragment_home_hm_empty_sub` | `hm_empty_sub` |
| `home.library.empty.title` | 36 | `fragment_home.xml:live_fragment_home_hm_empty_title` | `hm_empty_title` |
| `home.library.others` | 32 | `fragment_home.xml:home_rest_label` | `hm_others` |
| `home.library.title` | 32 | `fragment_home.xml:live_fragment_home_hm_library_title` | `hm_library_title` |
| `home.play` | 18 | `fragment_home.xml:live_fragment_home_hm_play` | `hm_play` |
| `home.tagline` | 48 | `fragment_home.xml:live_fragment_home_hm_tagline` | `hm_tagline` |
| `home.title` | 32 | `fragment_home.xml:home_title` | `hm_home_title` |
| `nav.game_lab` | 14 | `zayon_nav_bar.xml:live_zayon_nav_bar_hm_game` | `hm_game` |
| `nav.home` | 14 | `zayon_nav_bar.xml:live_zayon_nav_bar_hm_home_title` | `hm_home_title` |
| `nav.profile` | 14 | `zayon_nav_bar.xml:live_zayon_nav_bar_hm_profile_title` | `hm_profile_title` |
| `picker.add_game` | 24 | `ZayonGamePickerSheet Compose add game text` | `original label` |
| `picker.loading` | 32 | `ZayonGamePickerSheet Compose loading text` | `original label` |
| `profile.account_section` | 36 | `GuarlyProfileView account section` | `original label` |
| `profile.collection` | 24 | `GuarlyProfileView collection label` | `original label` |
| `profile.identity` | 28 | `GuarlyProfileView identity heading` | `original label` |
| `profile.milestones` | 28 | `GuarlyProfileView milestones heading` | `original label` |
| `profile.personalize` | 32 | `GuarlyProfileView identity action label` | `original label` |
| `profile.support.subtitle` | 64 | `GuarlyProfileView support subtitle` | `original label` |
| `profile.support.title` | 32 | `GuarlyProfileView support title` | `original label` |
| `profile.title` | 32 | `GuarlyProfileView header` | `original label` |
| `settings.appearance` | 32 | `settings_sheet.xml:live_settings_sheet_st_appearance`, `settings_sheet.xml:live_settings_sheet_st_appearance_2` | `st_appearance` |
| `settings.appearance.page.subtitle` | 80 | `settings_sheet.xml:live_settings_sheet_st_theme_page_sub` | `st_theme_page_sub` |
| `settings.language` | 32 | `settings_sheet.xml:live_settings_sheet_st_language`, `settings_sheet.xml:live_settings_sheet_st_language_2` | `st_language` |
| `settings.language.page.subtitle` | 80 | `settings_sheet.xml:live_settings_sheet_st_lang_page_sub` | `st_lang_page_sub` |
| `settings.language.subtitle` | 72 | `settings_sheet.xml:live_settings_sheet_st_lang_row_sub` | `st_lang_row_sub` |
| `settings.logs` | 32 | `settings_sheet.xml:live_settings_sheet_st_logs`, `settings_sheet.xml:live_settings_sheet_st_logs_2` | `st_logs` |
| `settings.logs.page.subtitle` | 80 | `settings_sheet.xml:live_settings_sheet_st_logs_page_sub` | `st_logs_page_sub` |
| `settings.logs.subtitle` | 72 | `settings_sheet.xml:live_settings_sheet_st_logs_row_sub` | `st_logs_row_sub` |
| `settings.theme.subtitle` | 72 | `settings_sheet.xml:live_settings_sheet_st_theme_row_sub` | `st_theme_row_sub` |
| `settings.title` | 36 | `settings_sheet.xml:live_settings_sheet_st_title` | `st_title` |

Icon-only Game Space rail tabs retain their icons and behavior; the visible game, performance, battery and graphics page headings are updateable. Dynamic account IDs/names, credits, session/license/permission states, metrics, playtime, actual test results, game names, eligibility warnings, and dialogs that explain billing or permission requirements are not routed through cosmetic labels. No arbitrary code/layout/feature change is hot-swappable through this map.
