package com.liusuwan.netease;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private interface Task {
        Object execute() throws Exception;
        void onSuccess(Object result);
    }

    private static final int REQUEST_LOGIN = 41;
    private static final int REQUEST_DOWNLOAD_TREE = 42;
    private static final int REQUEST_PICK_WALLPAPER = 43;
    private static final String PREF_DOWNLOAD_TREE_URI = "download_tree_uri";
    private static final String PREF_DOWNLOAD_TREE_NAME = "download_tree_name";
    private static final String QQ_GROUP = "1002946359";
    private static final String PREF_WELCOMED = "welcomed";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Song> songs = new ArrayList<Song>();
    private SharedPreferences preferences;
    private NeteaseApi api;
    private Appearance.Palette palette;
    private Button modeButton;
    private int modeIndex;
    private String[] modeLabels;
    private EditText keywordInput;
    private Button actionButton;
    private Button settingsButton;
    private Button downloadButton;
    private Button selectAllButton;
    private Button selectNoneButton;
    private CheckBox lyricCheckbox;
    private ListView songList;
    private ProgressBar progressBar;
    private TextView statusText;
    private TextView taskTitle;
    private TextView taskText;
    private LinearLayout taskContainer;
    private TextView logText;
    private TextView brandTitle;
    private ScrollView logScroll;
    private ImageView wallpaperImage;
    private View wallpaperScrim;
    private LinearLayout splitContainer;
    private LinearLayout listContainer;
    private LinearLayout panelContainer;
    private View splitHandle;
    private LinearLayout previewContainer;
    private LinearLayout commentContainer;
    private ImageView coverImage;
    private TextView panelTitle;
    private TextView panelArtist;
    private TextView panelAlbum;
    private TextView commentText;
    private Button previewButton;
    private PreviewPlayer previewPlayer;
    private long previewSongId = -1L;
    private int previewRequest;
    private boolean previewPreparing;
    private SongAdapter songAdapter;
    private String sourceDirectory = "搜索";
    private String pendingWallpaperTheme = "light";
    private Song selectedSong;
    private long selectedSongId = -1L;
    private boolean busy;
    private boolean downloading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = getSharedPreferences("settings", MODE_PRIVATE);
        // 先应用主题，保证 Dialog / 下拉层与主界面一致
        setTheme(Appearance.isDark(this, preferences)
                ? R.style.AppTheme_Dark : R.style.AppTheme);
        setContentView(R.layout.activity_main);
        palette = Appearance.palette(this, preferences);
        api = new NeteaseApi(preferences.getString("cookie", ""));

        modeButton = (Button) findViewById(R.id.mode_button);
        modeLabels = getResources().getStringArray(R.array.modes);
        keywordInput = (EditText) findViewById(R.id.keyword_input);
        actionButton = (Button) findViewById(R.id.action_button);
        settingsButton = (Button) findViewById(R.id.settings_button);
        downloadButton = (Button) findViewById(R.id.download_button);
        selectAllButton = (Button) findViewById(R.id.select_all_button);
        selectNoneButton = (Button) findViewById(R.id.select_none_button);
        lyricCheckbox = (CheckBox) findViewById(R.id.lyric_checkbox);
        songList = (ListView) findViewById(R.id.song_list);
        progressBar = (ProgressBar) findViewById(R.id.progress_bar);
        statusText = (TextView) findViewById(R.id.status_text);
        taskContainer = (LinearLayout) findViewById(R.id.task_container);
        taskTitle = (TextView) findViewById(R.id.task_title);
        taskText = (TextView) findViewById(R.id.task_text);
        logText = (TextView) findViewById(R.id.log_text);
        logScroll = (ScrollView) findViewById(R.id.log_scroll);
        wallpaperImage = (ImageView) findViewById(R.id.wallpaper_image);
        wallpaperScrim = findViewById(R.id.wallpaper_scrim);
        brandTitle = (TextView) findViewById(R.id.brand_title);
        splitContainer = (LinearLayout) findViewById(R.id.split_container);
        listContainer = (LinearLayout) findViewById(R.id.list_container);
        panelContainer = (LinearLayout) findViewById(R.id.panel_container);
        splitHandle = findViewById(R.id.split_handle);
        previewContainer = (LinearLayout) findViewById(R.id.preview_container);
        commentContainer = (LinearLayout) findViewById(R.id.comment_container);
        coverImage = (ImageView) findViewById(R.id.cover_image);
        panelTitle = (TextView) findViewById(R.id.panel_title);
        panelArtist = (TextView) findViewById(R.id.panel_artist);
        panelAlbum = (TextView) findViewById(R.id.panel_album);
        commentText = (TextView) findViewById(R.id.comment_text);
        previewButton = (Button) findViewById(R.id.preview_button);

        File[] cachedFiles = getCacheDir().listFiles();
        if (cachedFiles != null) {
            for (File cached : cachedFiles) {
                if (cached.getName().startsWith("preview_")) {
                    cached.delete();
                }
            }
        }
        previewPlayer = new PreviewPlayer(getCacheDir(), new PreviewPlayer.Listener() {
            @Override
            public void onPlaying() {
                updatePreviewButton(true);
            }

            @Override
            public void onFinished() {
                updatePreviewButton(false);
                appendLog("试听结束，临时文件已删除");
            }

            @Override
            public void onError(String message) {
                updatePreviewButton(false);
                appendLog("[试听失败] " + message);
            }
        });
        previewButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePreview();
            }
        });

        songAdapter = new SongAdapter(palette, Appearance.fontScale(preferences));
        songList.setAdapter(songAdapter);
        songList.setChoiceMode(ListView.CHOICE_MODE_NONE);
        songList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                loadPreview(songs.get(position));
            }
        });
        setupSplitDrag();
        applyTheme();
        applyWallpaper();
        updateLayout();
        applyPanelVisibility();
        lyricCheckbox.setChecked(preferences.getBoolean("with_lyric", true));
        lyricCheckbox.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                preferences.edit().putBoolean("with_lyric", isChecked).apply();
            }
        });
        modeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (busy) {
                    return;
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("选择功能")
                        .setSingleChoiceItems(modeLabels, modeIndex,
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        setMode(which);
                                        dialog.dismiss();
                                    }
                                })
                        .setNegativeButton("取消", null)
                        .show();
            }
        });
        setMode(0);
        actionButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                performAction();
            }
        });
        keywordInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView view, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    performAction();
                    return true;
                }
                return false;
            }
        });
        downloadButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startDownload();
            }
        });
        selectAllButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                checkAll(true);
            }
        });
        selectNoneButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                checkAll(false);
            }
        });
        settingsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showSettings();
            }
        });
        appendLog("下载目录: " + getDownloadLocationDescription());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                maybeShowWelcome();
            }
        }, 400);
    }

    private void setMode(int position) {
        modeIndex = position;
        modeButton.setText(modeLabels[position] + "  ▾");
        updateMode(position);
    }

    private void updateMode(int position) {
        String[] labels = {"搜索", "获取", "热门", "获取", "载入", "载入"};
        String[] hints = {"输入歌曲名", "输入歌曲 ID 或链接", "输入歌手名",
                "输入歌单 ID 或链接", "点击“载入”选择官方榜单", "点击“载入”获取每日推荐"};
        actionButton.setText(labels[position]);
        keywordInput.setHint(hints[position]);
        keywordInput.setEnabled(!busy && position < 4);
    }

    private void performAction() {
        if (busy) {
            return;
        }
        final int mode = modeIndex;
        final String keyword = keywordInput.getText().toString().trim();
        if (mode < 4 && keyword.length() == 0) {
            toast("请先输入内容");
            return;
        }
        if (mode == 0) {
            searchSongs(keyword);
        } else if (mode == 1) {
            loadSingle(keyword);
        } else if (mode == 2) {
            searchArtists(keyword);
        } else if (mode == 3) {
            loadPlaylist(keyword);
        } else if (mode == 4) {
            loadToplists();
        } else {
            loadDaily();
        }
    }

    private void searchSongs(final String keyword) {
        runTask("搜索中: " + keyword, new Task() {
            @Override
            public Object execute() throws Exception {
                return api.searchSongs(keyword, 30);
            }

            @SuppressWarnings("unchecked")
            @Override
            public void onSuccess(Object result) {
                fillSongs((List<Song>) result, "search", keyword);
            }
        });
    }

    private void loadSingle(final String text) {
        runTask("获取歌曲信息...", new Task() {
            @Override
            public Object execute() throws Exception {
                long id = Long.parseLong(NeteaseApi.extractId(text));
                return api.getSongDetail(id);
            }

            @Override
            public void onSuccess(Object result) {
                ArrayList<Song> resultSongs = new ArrayList<Song>();
                if (result != null) {
                    resultSongs.add((Song) result);
                }
                fillSongs(resultSongs, "single", "");
            }
        });
    }

    private void searchArtists(final String keyword) {
        runTask("搜索歌手: " + keyword, new Task() {
            @Override
            public Object execute() throws Exception {
                return api.searchArtists(keyword, 8);
            }

            @SuppressWarnings("unchecked")
            @Override
            public void onSuccess(Object result) {
                final List<JSONObject> artists = (List<JSONObject>) result;
                if (artists.isEmpty()) {
                    toast("没有找到该歌手");
                    statusText.setText("没有结果");
                    return;
                }
                String[] names = new String[artists.size()];
                for (int i = 0; i < artists.size(); i++) {
                    JSONObject artist = artists.get(i);
                    names[i] = artist.optString("name") + "（ID "
                            + artist.optLong("id") + "）";
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("选择歌手")
                        .setItems(names, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                loadArtist(artists.get(which));
                            }
                        }).show();
            }
        });
    }

    private void loadArtist(final JSONObject artist) {
        final String name = artist.optString("name");
        runTask("获取 " + name + " 的热门歌曲...", new Task() {
            @Override
            public Object execute() throws Exception {
                return api.getArtistHotSongs(artist.optLong("id"));
            }

            @SuppressWarnings("unchecked")
            @Override
            public void onSuccess(Object result) {
                fillSongs((List<Song>) result, "artist", name);
            }
        });
    }

    private void loadPlaylist(final String text) {
        runTask("获取歌单...", new Task() {
            @Override
            public Object execute() throws Exception {
                long id = Long.parseLong(NeteaseApi.extractId(text));
                return api.getPlaylistDetail(id);
            }

            @Override
            public void onSuccess(Object result) {
                JSONObject playlist = (JSONObject) result;
                fillSongs(api.songsFromPlaylist(playlist), "playlist",
                        playlist == null ? "未知歌单" : playlist.optString("name", "未知歌单"));
            }
        });
    }

    private void loadToplists() {
        runTask("获取官方榜单...", new Task() {
            @Override
            public Object execute() throws Exception {
                return api.getToplist();
            }

            @SuppressWarnings("unchecked")
            @Override
            public void onSuccess(Object result) {
                final List<JSONObject> lists = (List<JSONObject>) result;
                if (lists.isEmpty()) {
                    toast("没有获取到榜单");
                    return;
                }
                String[] names = new String[lists.size()];
                for (int i = 0; i < lists.size(); i++) {
                    names[i] = lists.get(i).optString("name");
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("选择榜单")
                        .setItems(names, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                loadToplist(lists.get(which));
                            }
                        }).show();
            }
        });
    }

    private void loadToplist(final JSONObject list) {
        final String name = list.optString("name");
        runTask("获取榜单歌曲: " + name, new Task() {
            @Override
            public Object execute() throws Exception {
                return api.getPlaylistDetail(list.optLong("id"));
            }

            @Override
            public void onSuccess(Object result) {
                fillSongs(api.songsFromPlaylist((JSONObject) result), "toplist", name);
            }
        });
    }

    private void loadDaily() {
        if (preferences.getString("cookie", "").trim().length() == 0) {
            toast("每日推荐需要登录，请先在“设置”里填写 Cookie");
            return;
        }
        runTask("获取每日推荐...", new Task() {
            @Override
            public Object execute() throws Exception {
                return api.getDailyRecommendSongs();
            }

            @SuppressWarnings("unchecked")
            @Override
            public void onSuccess(Object result) {
                fillSongs((List<Song>) result, "daily", "");
            }
        });
    }

    private void runTask(String status, final Task task) {
        busy = true;
        statusText.setText(status);
        progressBar.setIndeterminate(true);
        updateControls();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final Object result = task.execute();
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            finishTask();
                            task.onSuccess(result);
                        }
                    });
                } catch (final Exception error) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            finishTask();
                            showError(error);
                        }
                    });
                }
            }
        }, "netease-task").start();
    }

    private void finishTask() {
        busy = false;
        progressBar.setIndeterminate(false);
        progressBar.setProgress(0);
        updateControls();
    }

    private void fillSongs(List<Song> loaded, String sourceKind, String sourceName) {
        if (loaded == null || loaded.isEmpty()) {
            statusText.setText("没有找到歌曲");
            toast("没有找到歌曲");
            return;
        }
        songs.clear();
        songs.addAll(loaded);
        songAdapter.setSongs(songs);
        songAdapter.setAll(true);
        sourceDirectory = FileRules.sourceDirectory(sourceKind, sourceName);
        statusText.setText("共 " + loaded.size() + " 首，点勾选框选择下载，点歌曲预览");
        appendLog("已加载 " + loaded.size() + " 首，分类目录: " + sourceDirectory);
        loadPreview(loaded.get(0));
    }

    private void checkAll(boolean checked) {
        songAdapter.setAll(checked);
    }

    private void startDownload() {
        if (busy) {
            return;
        }
        final ArrayList<Song> selected = new ArrayList<Song>();
        for (int i = 0; i < songs.size(); i++) {
            if (songAdapter.isChecked(i)) {
                selected.add(songs.get(i));
            }
        }
        if (selected.isEmpty()) {
            toast("请先搜索并勾选要下载的歌曲");
            return;
        }

        busy = true;
        downloading = true;
        progressBar.setIndeterminate(false);
        progressBar.setProgress(0);
        taskText.setText("准备下载 " + selected.size() + " 首…");
        updateControls();
        final DownloadStorage outputStorage = createDownloadStorage();
        final String quality = preferences.getString("level", "exhigh");
        final boolean withLyric = lyricCheckbox.isChecked();
        new Thread(new Runnable() {
            @Override
            public void run() {
                Downloader downloader = new Downloader(api, outputStorage, quality,
                        withLyric, new Downloader.Listener() {
                    @Override
                    public void onLog(final String message) {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                appendLog(message);
                            }
                        });
                    }

                    @Override
                    public void onProgress(final int current, final int total,
                                           final String songName) {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                progressBar.setProgress(total == 0 ? 0 : current * 100 / total);
                                taskText.setText("正在下载 " + current + "/" + total
                                        + "：" + nullToEmpty(songName));
                                statusText.setText("[" + current + "/" + total + "] "
                                        + nullToEmpty(songName));
                            }
                        });
                    }

                    @Override
                    public void onComplete(final int succeeded, final int total,
                                           final String directory) {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                busy = false;
                                downloading = false;
                                progressBar.setProgress(100);
                                taskText.setText("已完成：成功 " + succeeded + " / " + total);
                                statusText.setText("完成：成功 " + succeeded + " / " + total);
                                appendLog("完成：成功 " + succeeded + " / " + total
                                        + "，保存在 " + directory);
                                updateControls();
                                new AlertDialog.Builder(MainActivity.this)
                                        .setTitle("下载完成")
                                        .setMessage("成功 " + succeeded + " / " + total
                                                + "\n保存位置:\n" + directory)
                                        .setPositiveButton("知道了", null)
                                        .show();
                            }
                        });
                    }

                    @Override
                    public void onError(final String message) {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                busy = false;
                                downloading = false;
                                progressBar.setProgress(0);
                                taskText.setText("下载失败：下载位置不可用");
                                statusText.setText("下载失败：下载位置不可用");
                                updateControls();
                                new AlertDialog.Builder(MainActivity.this)
                                        .setTitle("下载位置不可用")
                                        .setMessage(message)
                                        .setPositiveButton("重新设置", new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface dialog, int which) {
                                                showDownloadLocationSettings();
                                            }
                                        })
                                        .setNegativeButton("关闭", null)
                                        .show();
                            }
                        });
                    }
                });
                downloader.download(selected);
            }
        }, "netease-download").start();
    }

    private void updateControls() {
        actionButton.setEnabled(!busy);
        settingsButton.setEnabled(!busy);
        downloadButton.setEnabled(!busy);
        selectAllButton.setEnabled(!busy);
        selectNoneButton.setEnabled(!busy);
        lyricCheckbox.setEnabled(!busy);
        modeButton.setEnabled(!busy);
        keywordInput.setEnabled(!busy && modeIndex < 4);
    }

    private void showSettings() {
        String level = preferences.getString("level", "exhigh");
        String quality = "exhigh".equals(level) ? "320k 极高"
                : ("higher".equals(level) ? "192k 较高" : "128k 标准");
        String login = preferences.getString("cookie", "").trim().length() == 0
                ? "账号登录" : "账号登录（已保存登录状态）";
        String location = hasCustomDownloadLocation() ? "自定义目录" : "默认目录";
        String[] items = {login, "音质：" + quality, "手动填写 Cookie",
                "下载位置：" + location, "界面设置",
                "加入 QQ 群（" + QQ_GROUP + "）", "关于"};
        new AlertDialog.Builder(this)
                .setTitle("设置")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            openLogin();
                        } else if (which == 1) {
                            showQualitySettings();
                        } else if (which == 2) {
                            showCookieSettings();
                        } else if (which == 3) {
                            showDownloadLocationSettings();
                        } else if (which == 4) {
                            showInterfaceSettings();
                        } else if (which == 5) {
                            showQqGroup();
                        } else if (which == 6) {
                            showAbout();
                        }
                    }
                }).show();
    }

    // ==================== 外观 / 壁纸 ====================
    private void applyTheme() {
        palette = Appearance.palette(this, preferences);
        float scale = Appearance.fontScale(preferences);
        findViewById(R.id.content_root).setBackgroundColor(palette.windowBg);

        styleButton(modeButton, false);
        styleButton(settingsButton, false);
        styleButton(actionButton, false);
        styleButton(downloadButton, true);
        styleButton(previewButton, false);
        styleButton(selectAllButton, false);
        styleButton(selectNoneButton, false);

        keywordInput.setTextColor(palette.text);
        keywordInput.setHintTextColor(palette.textMuted);
        keywordInput.setBackgroundTintList(ColorStateList.valueOf(palette.accent));

        lyricCheckbox.setTextColor(palette.text);
        lyricCheckbox.setButtonTintList(ColorStateList.valueOf(palette.accent));
        lyricCheckbox.setTextSize(Appearance.sp(14f, scale));

        progressBar.setProgressTintList(ColorStateList.valueOf(palette.accent));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(palette.panelAlt));

        statusText.setTextColor(palette.text);
        statusText.setTextSize(Appearance.sp(14f, scale));
        GradientDrawable taskShape = new GradientDrawable();
        taskShape.setColor(palette.panelBg);
        taskShape.setCornerRadius(dp(10));
        taskContainer.setBackground(taskShape);
        taskTitle.setTextColor(palette.text);
        taskTitle.setTextSize(Appearance.sp(13f, scale));
        taskText.setTextColor(palette.textMuted);
        taskText.setTextSize(Appearance.sp(13f, scale));
        logText.setTextColor(palette.text);
        logText.setTextSize(Appearance.sp(12f, scale));
        logScroll.setBackgroundColor(palette.logBg);

        songList.setBackgroundColor(palette.panelBg);
        songList.setDivider(new ColorDrawable(palette.border));
        songList.setDividerHeight(dp(1));
        songAdapter.setPalette(palette, scale);

        GradientDrawable panelShape = new GradientDrawable();
        panelShape.setColor(palette.panelBg);
        panelShape.setCornerRadius(dp(12));
        panelContainer.setBackground(panelShape);
        panelTitle.setTextColor(palette.text);
        panelTitle.setTextSize(Appearance.sp(17f, scale));
        panelArtist.setTextColor(palette.text);
        panelArtist.setTextSize(Appearance.sp(14f, scale));
        panelAlbum.setTextColor(palette.textMuted);
        panelAlbum.setTextSize(Appearance.sp(12f, scale));
        TextView commentHeader = (TextView) findViewById(R.id.comment_header);
        commentHeader.setTextColor(palette.text);
        commentHeader.setTextSize(Appearance.sp(14f, scale));
        commentText.setTextColor(palette.text);
        commentText.setTextSize(Appearance.sp(13f, scale));
        splitHandle.setBackgroundColor(palette.border);
        coverImage.setBackgroundColor(palette.panelAlt);

        brandTitle.setTextColor(palette.accent);
        brandTitle.setTextSize(Appearance.sp(20f, scale));
        keywordInput.setTextColor(palette.text);
        keywordInput.setHintTextColor(palette.textMuted);
        if (Build.VERSION.SDK_INT >= 21) {
            keywordInput.setBackgroundTintList(ColorStateList.valueOf(palette.border));
        }

        getWindow().setStatusBarColor(palette.windowBg);
        getWindow().setNavigationBarColor(palette.windowBg);
    }

    private void styleButton(Button button, boolean accent) {
        int background = accent ? palette.accent : palette.panelAlt;
        int foreground = accent ? Color.WHITE : palette.text;
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(10));
        button.setBackground(shape);
        button.setTextColor(foreground);
        button.setTextSize(Appearance.sp(14f, Appearance.fontScale(preferences)));
    }

    private void applyWallpaper() {
        String themeKey = palette.dark ? "dark" : "light";
        String type = preferences.getString("wallpaper_" + themeKey + "_type", "preset");
        String value = preferences.getString("wallpaper_" + themeKey + "_value",
                palette.dark ? "preset-charcoal" : "preset-white");
        Drawable drawable = null;
        if ("image".equals(type)) {
            File file = new File(new File(getFilesDir(), "appearance"), value);
            Bitmap bitmap = CoverLoader.decodeFile(file,
                    getResources().getDisplayMetrics().widthPixels,
                    getResources().getDisplayMetrics().heightPixels);
            if (bitmap != null) {
                drawable = new BitmapDrawable(getResources(), bitmap);
            }
        }
        if (drawable == null) {
            String[] colors = Appearance.presetColors(value);
            drawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{Color.parseColor(colors[0]), Color.parseColor(colors[1])});
        }
        wallpaperImage.setImageDrawable(drawable);
        wallpaperScrim.setBackgroundColor(Color.argb(150,
                Color.red(palette.windowBg), Color.green(palette.windowBg),
                Color.blue(palette.windowBg)));
    }

    private void saveWallpaper(String theme, Uri uri) {
        InputStream input = null;
        FileOutputStream output = null;
        try {
            File folder = new File(getFilesDir(), "appearance");
            if (!folder.exists() && !folder.mkdirs()) {
                throw new IOException("无法创建壁纸目录");
            }
            File[] old = folder.listFiles();
            if (old != null) {
                for (File file : old) {
                    if (file.getName().startsWith("wall_" + theme + ".")) {
                        file.delete();
                    }
                }
            }
            String name = "wall_" + theme + ".img";
            input = getContentResolver().openInputStream(uri);
            if (input == null) {
                throw new IOException("无法读取所选图片");
            }
            output = new FileOutputStream(new File(folder, name));
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            preferences.edit()
                    .putString("wallpaper_" + theme + "_type", "image")
                    .putString("wallpaper_" + theme + "_value", name)
                    .apply();
            applyWallpaper();
            toast("壁纸已保存");
        } catch (Exception error) {
            showError(new IOException("保存壁纸失败：" + error.getMessage()));
        } finally {
            try {
                if (input != null) {
                    input.close();
                }
                if (output != null) {
                    output.close();
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void showInterfaceSettings() {
        String[] items = {
                "主题：" + themeLabel(),
                "强调色：" + Appearance.accentLabel(preferences),
                "字号：" + fontLabel(),
                "布局：" + layoutLabel(),
                "显示模块",
                "浅色壁纸：" + wallpaperLabel("light"),
                "深色壁纸：" + wallpaperLabel("dark")
        };
        new AlertDialog.Builder(this)
                .setTitle("界面设置")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            showThemeSettings();
                        } else if (which == 1) {
                            showAccentSettings();
                        } else if (which == 2) {
                            showFontSettings();
                        } else if (which == 3) {
                            showLayoutSettings();
                        } else if (which == 4) {
                            showModuleSettings();
                        } else if (which == 5) {
                            showWallpaperSettings("light");
                        } else {
                            showWallpaperSettings("dark");
                        }
                    }
                }).show();
    }

    private void showThemeSettings() {
        int selected = 0;
        String current = preferences.getString(Appearance.KEY_THEME, "system");
        for (int i = 0; i < Appearance.THEMES.length; i++) {
            if (Appearance.THEMES[i].equals(current)) {
                selected = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("主题")
                .setSingleChoiceItems(Appearance.THEME_LABELS, selected,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                preferences.edit()
                                        .putString(Appearance.KEY_THEME, Appearance.THEMES[which])
                                        .apply();
                                dialog.dismiss();
                                recreate();
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showAccentSettings() {
        new AlertDialog.Builder(this)
                .setTitle("强调色")
                .setSingleChoiceItems(Appearance.ACCENT_LABELS,
                        Appearance.accentIndex(preferences),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                preferences.edit()
                                        .putString(Appearance.KEY_ACCENT, Appearance.ACCENTS[which])
                                        .apply();
                                dialog.dismiss();
                                applyTheme();
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showFontSettings() {
        int selected = 1;
        String current = preferences.getString(Appearance.KEY_FONT_SCALE, "medium");
        for (int i = 0; i < Appearance.FONT_SCALES.length; i++) {
            if (Appearance.FONT_SCALES[i].equals(current)) {
                selected = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("字号")
                .setSingleChoiceItems(Appearance.FONT_LABELS, selected,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                preferences.edit()
                                        .putString(Appearance.KEY_FONT_SCALE,
                                                Appearance.FONT_SCALES[which]).apply();
                                dialog.dismiss();
                                applyTheme();
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showLayoutSettings() {
        int selected = "stack".equals(preferences.getString(Appearance.KEY_LAYOUT, "side")) ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle("布局")
                .setSingleChoiceItems(Appearance.LAYOUT_LABELS, selected,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                preferences.edit()
                                        .putString(Appearance.KEY_LAYOUT, Appearance.LAYOUTS[which])
                                        .apply();
                                dialog.dismiss();
                                updateLayout();
                                applyPanelVisibility();
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showModuleSettings() {
        final String[] labels = {"日志", "封面预览", "热门评论"};
        final String[] keys = {Appearance.KEY_PANEL_LOG,
                Appearance.KEY_PANEL_PREVIEW, Appearance.KEY_PANEL_COMMENTS};
        final boolean[] checked = new boolean[keys.length];
        for (int i = 0; i < keys.length; i++) {
            checked[i] = preferences.getBoolean(keys[i],
                    !Appearance.KEY_PANEL_LOG.equals(keys[i]));
        }
        new AlertDialog.Builder(this)
                .setTitle("显示模块")
                .setMultiChoiceItems(labels, checked,
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                                checked[which] = isChecked;
                            }
                        })
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        SharedPreferences.Editor editor = preferences.edit();
                        for (int i = 0; i < keys.length; i++) {
                            editor.putBoolean(keys[i], checked[i]);
                        }
                        editor.apply();
                        applyPanelVisibility();
                        updateLayout();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showWallpaperSettings(final String theme) {
        String[] items = {"选择本地图片…", "内置预设…", "恢复默认"};
        new AlertDialog.Builder(this)
                .setTitle(("light".equals(theme) ? "浅色" : "深色") + "壁纸")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            pendingWallpaperTheme = theme;
                            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            intent.addCategory(Intent.CATEGORY_OPENABLE);
                            intent.setType("image/*");
                            try {
                                startActivityForResult(intent, REQUEST_PICK_WALLPAPER);
                            } catch (Exception error) {
                                toast("无法打开图片选择器");
                            }
                        } else if (which == 1) {
                            showPresetSettings(theme);
                        } else {
                            preferences.edit()
                                    .putString("wallpaper_" + theme + "_type", "preset")
                                    .putString("wallpaper_" + theme + "_value",
                                            "dark".equals(theme) ? "preset-charcoal" : "preset-white")
                                    .apply();
                            applyWallpaper();
                            toast("已恢复默认壁纸");
                        }
                    }
                }).show();
    }

    private void showPresetSettings(final String theme) {
        final List<String[]> presets = new ArrayList<String[]>();
        List<String> names = new ArrayList<String>();
        for (String[] preset : Appearance.PRESETS) {
            if (theme.equals(preset[2])) {
                presets.add(preset);
                names.add(preset[1]);
            }
        }
        String current = preferences.getString("wallpaper_" + theme + "_value", "");
        int selected = 0;
        for (int i = 0; i < presets.size(); i++) {
            if (presets.get(i)[0].equals(current)) {
                selected = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("内置壁纸")
                .setSingleChoiceItems(names.toArray(new String[0]), selected,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                preferences.edit()
                                        .putString("wallpaper_" + theme + "_type", "preset")
                                        .putString("wallpaper_" + theme + "_value",
                                                presets.get(which)[0])
                                        .apply();
                                dialog.dismiss();
                                applyWallpaper();
                                toast("壁纸已更新");
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private String themeLabel() {
        String current = preferences.getString(Appearance.KEY_THEME, "system");
        for (int i = 0; i < Appearance.THEMES.length; i++) {
            if (Appearance.THEMES[i].equals(current)) {
                return Appearance.THEME_LABELS[i];
            }
        }
        return Appearance.THEME_LABELS[0];
    }

    private String fontLabel() {
        String current = preferences.getString(Appearance.KEY_FONT_SCALE, "medium");
        for (int i = 0; i < Appearance.FONT_SCALES.length; i++) {
            if (Appearance.FONT_SCALES[i].equals(current)) {
                return Appearance.FONT_LABELS[i];
            }
        }
        return Appearance.FONT_LABELS[1];
    }

    private String layoutLabel() {
        String current = preferences.getString(Appearance.KEY_LAYOUT, "side");
        for (int i = 0; i < Appearance.LAYOUTS.length; i++) {
            if (Appearance.LAYOUTS[i].equals(current)) {
                return Appearance.LAYOUT_LABELS[i];
            }
        }
        return Appearance.LAYOUT_LABELS[0];
    }

    private String wallpaperLabel(String theme) {
        String type = preferences.getString("wallpaper_" + theme + "_type", "preset");
        String value = preferences.getString("wallpaper_" + theme + "_value",
                "dark".equals(theme) ? "preset-charcoal" : "preset-white");
        return "image".equals(type) ? "本地图片" : Appearance.presetLabel(value);
    }

    // ==================== 布局 / 预览 ====================
    private void updateLayout() {
        boolean side = !"stack".equals(preferences.getString(Appearance.KEY_LAYOUT, "side"));
        splitContainer.setOrientation(side
                ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int panelSize;
        if (side) {
            panelSize = Math.min(dp(300),
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.55f));
        } else {
            panelSize = dp(300);
        }
        LinearLayout.LayoutParams listParams =
                (LinearLayout.LayoutParams) listContainer.getLayoutParams();
        LinearLayout.LayoutParams panelParams =
                (LinearLayout.LayoutParams) panelContainer.getLayoutParams();
        LinearLayout.LayoutParams handleParams =
                (LinearLayout.LayoutParams) splitHandle.getLayoutParams();
        if (side) {
            listParams.width = 0;
            listParams.height = LinearLayout.LayoutParams.MATCH_PARENT;
            listParams.weight = 1;
            panelParams.width = panelSize;
            panelParams.height = LinearLayout.LayoutParams.MATCH_PARENT;
            panelParams.weight = 0;
            handleParams.width = dp(6);
            handleParams.height = LinearLayout.LayoutParams.MATCH_PARENT;
            handleParams.weight = 0;
            int coverSize = Math.min(160,
                    (int) (panelSize / getResources().getDisplayMetrics().density) - 16);
            setCoverSize(Math.max(120, coverSize));
        } else {
            listParams.width = LinearLayout.LayoutParams.MATCH_PARENT;
            listParams.height = 0;
            listParams.weight = 1;
            panelParams.width = LinearLayout.LayoutParams.MATCH_PARENT;
            panelParams.height = panelSize;
            panelParams.weight = 0;
            handleParams.width = LinearLayout.LayoutParams.MATCH_PARENT;
            handleParams.height = dp(6);
            handleParams.weight = 0;
            setCoverSize(100);
        }
        listContainer.setLayoutParams(listParams);
        panelContainer.setLayoutParams(panelParams);
        splitHandle.setLayoutParams(handleParams);
        if (selectedSong != null) {
            loadPreview(selectedSong);
        }
    }

    private void setCoverSize(int sizeDp) {
        LinearLayout.LayoutParams params =
                (LinearLayout.LayoutParams) coverImage.getLayoutParams();
        params.width = dp(sizeDp);
        params.height = dp(sizeDp);
        coverImage.setLayoutParams(params);
    }

    private void setupSplitDrag() {
        splitHandle.setOnTouchListener(new View.OnTouchListener() {
            private float startPos;
            private int startSize;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                boolean side = !"stack".equals(
                        preferences.getString(Appearance.KEY_LAYOUT, "side"));
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    startPos = side ? event.getRawX() : event.getRawY();
                    startSize = side ? panelContainer.getWidth()
                            : panelContainer.getHeight();
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    float delta = (side ? event.getRawX() : event.getRawY()) - startPos;
                    int newSize = Math.round(startSize - delta);
                    int min = dp(side ? 180 : 160);
                    int max = dp(side ? 420 : 360);
                    if (newSize < min) {
                        newSize = min;
                    }
                    if (newSize > max) {
                        newSize = max;
                    }
                    LinearLayout.LayoutParams params =
                            (LinearLayout.LayoutParams) panelContainer.getLayoutParams();
                    if (side) {
                        params.width = newSize;
                    } else {
                        params.height = newSize;
                    }
                    panelContainer.setLayoutParams(params);
                    return true;
                }
                return false;
            }
        });
    }

    private void applyPanelVisibility() {
        boolean preview = preferences.getBoolean(Appearance.KEY_PANEL_PREVIEW, true);
        boolean comments = preferences.getBoolean(Appearance.KEY_PANEL_COMMENTS, true);
        boolean logs = preferences.getBoolean(Appearance.KEY_PANEL_LOG, false);
        previewContainer.setVisibility(preview ? View.VISIBLE : View.GONE);
        commentContainer.setVisibility(comments ? View.VISIBLE : View.GONE);
        boolean showPanel = preview || comments;
        panelContainer.setVisibility(showPanel ? View.VISIBLE : View.GONE);
        splitHandle.setVisibility(showPanel ? View.VISIBLE : View.GONE);
        logScroll.setVisibility(logs ? View.VISIBLE : View.GONE);
    }

    private void updatePreviewButton(boolean playing) {
        if (previewButton == null) {
            return;
        }
        previewButton.setEnabled(selectedSong != null);
        previewButton.setText(playing ? "停止试听" : "试听（临时）");
    }

    private void togglePreview() {
        final Song song = selectedSong;
        if (song == null) {
            return;
        }
        if (previewPreparing || (previewPlayer != null && previewPlayer.isActive())) {
            previewPreparing = false;
            previewRequest++;
            if (previewPlayer != null) {
                previewPlayer.stop();
            }
            updatePreviewButton(false);
            appendLog("已停止试听，临时文件已删除");
            return;
        }
        previewSongId = song.id;
        previewPreparing = true;
        final int request = ++previewRequest;
        previewButton.setEnabled(true);
        previewButton.setText("取消试听");
        appendLog("试听: " + nullToEmpty(song.name) + " - " + nullToEmpty(song.artists)
                + "（临时下载，播完自动删除）");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String address = "";
                String type = "mp3";
                String failure = null;
                try {
                    JSONObject info = api.getSongUrl(song.id, "standard");
                    if (info == null || info.optString("url", "").length() == 0) {
                        info = api.getSongUrl(song.id, "higher");
                    }
                    if (info != null) {
                        address = info.optString("url", "");
                        type = info.optString("type", "mp3");
                    }
                    if (address.length() == 0) {
                        failure = "无法获取播放地址（VIP / 版权 / 地区限制）";
                    }
                } catch (Exception error) {
                    failure = "获取播放地址失败：" + error.getMessage();
                }
                final String finalAddress = address;
                final String finalType = type;
                final String finalFailure = failure;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        previewPreparing = false;
                        if (request != previewRequest || selectedSongId != song.id) {
                            updatePreviewButton(false);
                            return;
                        }
                        if (finalAddress.length() == 0) {
                            updatePreviewButton(false);
                            appendLog("[试听失败] " + finalFailure);
                            return;
                        }
                        previewPlayer.play(finalAddress, finalType);
                    }
                });
            }
        }, "preview-resolve").start();
    }

    @Override
    protected void onDestroy() {
        previewPreparing = false;
        previewRequest++;
        if (previewPlayer != null) {
            previewPlayer.release();
        }
        super.onDestroy();
    }

    private void loadPreview(final Song song) {
        if (song == null) {
            return;
        }
        selectedSong = song;
        selectedSongId = song.id;
        if ((previewPreparing
                || (previewPlayer != null && previewPlayer.isActive()))
                && previewSongId != song.id) {
            previewPreparing = false;
            previewRequest++;
            if (previewPlayer != null) {
                previewPlayer.stop();
            }
            appendLog("已停止试听，临时文件已删除");
        }
        previewButton.setEnabled(true);
        if (previewPreparing) {
            previewButton.setText("取消试听");
        } else if (previewPlayer != null && previewPlayer.isActive()) {
            previewButton.setText("停止试听");
        } else {
            previewButton.setText("试听（临时）");
        }
        panelTitle.setText(nullToEmpty(song.name));
        panelArtist.setText(nullToEmpty(song.artists));
        panelAlbum.setText(nullToEmpty(song.album));
        coverImage.setImageDrawable(null);
        final boolean wantComments = preferences.getBoolean(
                Appearance.KEY_PANEL_COMMENTS, true);
        commentText.setText(wantComments ? "加载评论中…" : "");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Bitmap bitmap = CoverLoader.fetch(MainActivity.this, song.coverUrl);
                final List<JSONObject> comments = wantComments
                        ? safeComments(song.id) : null;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (selectedSongId != song.id) {
                            return;
                        }
                        if (bitmap != null) {
                            coverImage.setImageBitmap(bitmap);
                        }
                        if (comments != null) {
                            renderComments(comments);
                        }
                    }
                });
            }
        }, "cover-loader").start();
    }

    private List<JSONObject> safeComments(long songId) {
        try {
            return api.getHotComments(songId, 30);
        } catch (Exception error) {
            return new ArrayList<JSONObject>();
        }
    }

    private void renderComments(List<JSONObject> comments) {
        if (comments == null || comments.isEmpty()) {
            commentText.setText("暂无热门评论");
            return;
        }
        StringBuilder text = new StringBuilder();
        for (JSONObject comment : comments) {
            text.append(comment.optString("user", "匿名"))
                    .append(" · ").append(comment.optLong("liked", 0L))
                    .append(" 赞\n");
            text.append(comment.optString("content", "")).append("\n\n");
        }
        commentText.setText(text.toString());
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void maybeShowWelcome() {
        if (preferences.getBoolean(PREF_WELCOMED, false)) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("安装完成")
                .setMessage("欢迎使用 小云下载！\n\n"
                        + "· 输入歌名即可搜索下载\n"
                        + "· 设置 → 界面设置：主题、壁纸、字号、布局\n"
                        + "· 选中歌曲可预览封面和热门评论\n"
                        + "· 设置 → 加入 QQ 群：" + QQ_GROUP + "\n\n"
                        + "祝你使用愉快。")
                .setPositiveButton("开始使用", null)
                .show();
        preferences.edit().putBoolean(PREF_WELCOMED, true).apply();
    }

    private void showQqGroup() {
        new AlertDialog.Builder(this)
                .setTitle("加入 QQ 群")
                .setMessage("小云下载 用户群：" + QQ_GROUP)
                .setPositiveButton("复制群号", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        android.content.ClipboardManager clipboard =
                                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        if (clipboard != null) {
                            clipboard.setPrimaryClip(android.content.ClipData
                                    .newPlainText("QQ群", QQ_GROUP));
                            toast("QQ 群号已复制");
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void openLogin() {
        startActivityForResult(new Intent(this, LoginActivity.class), REQUEST_LOGIN);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_LOGIN) {
            if (resultCode != RESULT_OK || data == null) {
                return;
            }
            String cookie = data.getStringExtra(LoginActivity.EXTRA_COOKIE);
            if (cookie == null || cookie.length() == 0) {
                return;
            }
            preferences.edit().putString("cookie", cookie).apply();
            api.setCookie(cookie);
            statusText.setText("账号登录成功");
            appendLog("账号登录成功，登录状态已自动保存");
            toast("登录状态已保存");
            return;
        }
        if (requestCode == REQUEST_PICK_WALLPAPER) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                saveWallpaper(pendingWallpaperTheme, data.getData());
            }
            return;
        }
        if (requestCode != REQUEST_DOWNLOAD_TREE || resultCode != RESULT_OK || data == null) {
            return;
        }
        Uri treeUri = data.getData();
        if (treeUri == null) {
            showError(new IOException("系统目录选择器没有返回目录，请重新选择"));
            return;
        }
        int requiredFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        int takeFlags = data.getFlags() & requiredFlags;
        if (takeFlags != requiredFlags) {
            showError(new IOException("所选目录未授予完整读写权限，请重新选择手机或 SD 卡目录"));
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(treeUri, takeFlags);
            String name = DocumentsContract.getTreeDocumentId(treeUri);
            preferences.edit()
                    .putString(PREF_DOWNLOAD_TREE_URI, treeUri.toString())
                    .putString(PREF_DOWNLOAD_TREE_NAME, name)
                    .apply();
            appendLog("下载位置已更改: " + name + "\n" + treeUri);
            toast("下载位置已保存，重启后仍可写入");
        } catch (Exception error) {
            String detail = error.getMessage();
            showError(new IOException("保存下载位置授权失败，请重新选择目录"
                    + (detail == null || detail.length() == 0 ? "" : ": " + detail)));
        }
    }

    private void showQualitySettings() {
        final String[] values = {"exhigh", "higher", "standard"};
        String[] labels = {"320k 极高", "192k 较高", "128k 标准"};
        String current = preferences.getString("level", "exhigh");
        int selected = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                selected = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("选择音质")
                .setSingleChoiceItems(labels, selected, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        preferences.edit().putString("level", values[which]).apply();
                        dialog.dismiss();
                        toast("音质已保存");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showCookieSettings() {
        final EditText input = new EditText(this);
        input.setHint("MUSIC_U=xxx（VIP / 每日推荐需要）");
        input.setText(preferences.getString("cookie", ""));
        input.setSingleLine(false);
        input.setMinLines(2);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);
        new AlertDialog.Builder(this)
                .setTitle("登录 Cookie")
                .setView(input)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String cookie = input.getText().toString().trim();
                        preferences.edit().putString("cookie", cookie).apply();
                        api.setCookie(cookie);
                        toast("Cookie 已保存");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showDownloadLocationSettings() {
        String message = getDownloadLocationDescription()
                + "\n\n每批歌曲和对应的 .lrc 歌词都会放在来源分类子目录中。"
                + "\n可通过系统目录选择器选择手机或 SD 卡目录，读写授权会持久保存。";
        if (hasCustomDownloadLocation()) {
            message += "\n\n若授权失效或目录被删除，下载会明确报错，不会自动改存到默认目录。";
        } else {
            message += "\n\n当前默认目录无需存储权限。";
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("下载位置")
                .setMessage(message)
                .setPositiveButton("选择目录", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        chooseDownloadLocation();
                    }
                })
                .setNegativeButton("取消", null);
        if (hasCustomDownloadLocation()) {
            builder.setNeutralButton("恢复默认", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    preferences.edit()
                            .remove(PREF_DOWNLOAD_TREE_URI)
                            .remove(PREF_DOWNLOAD_TREE_NAME)
                            .apply();
                    appendLog("已恢复默认下载目录: " + getDownloadRoot().getAbsolutePath());
                    toast("已恢复默认下载位置");
                }
            });
        }
        builder.show();
    }

    private void chooseDownloadLocation() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_DOWNLOAD_TREE);
        } catch (Exception error) {
            showError(new IOException("无法打开系统目录选择器，请检查系统文档管理功能是否可用"));
        }
    }

    private DownloadStorage createDownloadStorage() {
        String treeUri = preferences.getString(PREF_DOWNLOAD_TREE_URI, "");
        if (treeUri.trim().length() == 0) {
            return new FileDownloadStorage(new File(getDownloadRoot(), sourceDirectory));
        }
        return new SafDownloadStorage(getContentResolver(), Uri.parse(treeUri), sourceDirectory);
    }

    private boolean hasCustomDownloadLocation() {
        return preferences.getString(PREF_DOWNLOAD_TREE_URI, "").trim().length() > 0;
    }

    private String getDownloadLocationDescription() {
        if (!hasCustomDownloadLocation()) {
            return getDownloadRoot().getAbsolutePath();
        }
        String name = preferences.getString(PREF_DOWNLOAD_TREE_NAME, "自定义目录");
        return name + "\n" + preferences.getString(PREF_DOWNLOAD_TREE_URI, "");
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle("关于")
                .setMessage("小云下载 Android v2.0.2\n\n"
                        + "支持搜索、单曲、歌手、歌单、榜单和每日推荐。\n"
                        + "支持深浅主题、壁纸、封面预览、热门评论、临时试听与界面自定义。\n"
                        + "QQ 群：1002946359（设置 → 加入 QQ 群）\n"
                        + "请仅下载您有权保存和使用的音乐。")
                .setPositiveButton("知道了", null)
                .show();
    }

    private File getDownloadRoot() {
        File root = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (root == null) {
            root = new File(getFilesDir(), "Music");
        }
        if (!root.exists()) {
            root.mkdirs();
        }
        return root;
    }

    private void appendLog(String message) {
        if (message == null || message.trim().length() == 0) {
            return;
        }
        logText.append(message + "\n");
        if (logText.getText().length() > 12000) {
            CharSequence text = logText.getText();
            logText.setText(text.subSequence(text.length() - 8000, text.length()));
        }
    }

    private void showError(Exception error) {
        String message = error.getMessage();
        if (message == null || message.length() == 0) {
            message = error.getClass().getSimpleName();
        }
        statusText.setText("出错了: " + message);
        appendLog("[错误] " + message);
        new AlertDialog.Builder(this)
                .setTitle("出错了")
                .setMessage(message)
                .setPositiveButton("知道了", null)
                .show();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
