package com.liusuwan.netease;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.util.SparseBooleanArray;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private interface Task {
        Object execute() throws Exception;
        void onSuccess(Object result);
    }

    private static final int REQUEST_LOGIN = 41;
    private static final int REQUEST_DOWNLOAD_TREE = 42;
    private static final String PREF_DOWNLOAD_TREE_URI = "download_tree_uri";
    private static final String PREF_DOWNLOAD_TREE_NAME = "download_tree_name";
    private static final String ACTIVATION_CODE = "1002946359";
    private static final String QQ_GROUP = "1002946359";
    private static final String PREF_ACTIVATED = "activated";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Song> songs = new ArrayList<Song>();
    private SharedPreferences preferences;
    private NeteaseApi api;
    private Spinner modeSpinner;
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
    private TextView logText;
    private ArrayAdapter<String> songAdapter;
    private String sourceDirectory = "搜索";
    private boolean busy;
    private boolean downloading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = getSharedPreferences("settings", MODE_PRIVATE);
        // 激活门禁：未激活先弹激活框，通过后 recreate 走正常初始化
        if (!preferences.getBoolean(PREF_ACTIVATED, false)) {
            showActivationGate();
            return;
        }
        setContentView(R.layout.activity_main);
        api = new NeteaseApi(preferences.getString("cookie", ""));

        modeSpinner = (Spinner) findViewById(R.id.mode_spinner);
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
        logText = (TextView) findViewById(R.id.log_text);

        songAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_multiple_choice);
        songList.setAdapter(songAdapter);
        songList.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        lyricCheckbox.setChecked(preferences.getBoolean("with_lyric", true));
        lyricCheckbox.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                preferences.edit().putBoolean("with_lyric", isChecked).apply();
            }
        });
        modeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateMode(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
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
        final int mode = modeSpinner.getSelectedItemPosition();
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
        songAdapter.clear();
        for (int i = 0; i < loaded.size(); i++) {
            Song song = loaded.get(i);
            StringBuilder display = new StringBuilder(nullToEmpty(song.name));
            display.append('\n').append(nullToEmpty(song.artists));
            if (song.album != null && song.album.length() > 0) {
                display.append(" · ").append(song.album);
            }
            if (song.fee != null && song.fee.length() > 0) {
                display.append(" · ").append(song.fee);
            }
            songAdapter.add(display.toString());
        }
        songAdapter.notifyDataSetChanged();
        for (int i = 0; i < loaded.size(); i++) {
            songList.setItemChecked(i, true);
        }
        sourceDirectory = FileRules.sourceDirectory(sourceKind, sourceName);
        statusText.setText("共 " + loaded.size() + " 首，点击歌曲可切换勾选");
        appendLog("已加载 " + loaded.size() + " 首，分类目录: " + sourceDirectory);
    }

    private void checkAll(boolean checked) {
        for (int i = 0; i < songs.size(); i++) {
            songList.setItemChecked(i, checked);
        }
        songAdapter.notifyDataSetChanged();
    }

    private void startDownload() {
        if (busy) {
            return;
        }
        SparseBooleanArray checked = songList.getCheckedItemPositions();
        final ArrayList<Song> selected = new ArrayList<Song>();
        for (int i = 0; i < songs.size(); i++) {
            if (checked.get(i)) {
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
        modeSpinner.setEnabled(!busy);
        keywordInput.setEnabled(!busy && modeSpinner.getSelectedItemPosition() < 4);
    }

    private void showSettings() {
        String level = preferences.getString("level", "exhigh");
        String quality = "exhigh".equals(level) ? "320k 极高"
                : ("higher".equals(level) ? "192k 较高" : "128k 标准");
        String login = preferences.getString("cookie", "").trim().length() == 0
                ? "账号登录" : "账号登录（已保存登录状态）";
        String location = hasCustomDownloadLocation() ? "自定义目录" : "默认目录";
        String[] items = {login, "音质：" + quality, "手动填写 Cookie",
                "下载位置：" + location, "关于", "重置激活"};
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
                            showAbout();
                        } else if (which == 5) {
                            resetActivation();
                        }
                    }
                }).show();
    }

    private void showActivationGate() {
        final EditText input = new EditText(this);
        input.setHint("请输入激活码");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding, padding, padding);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("激活")
                .setMessage("请输入激活码以使用小云下载\n\n激活码可加入 QQ 群 " + QQ_GROUP + " 获取")
                .setView(input)
                .setCancelable(false)
                .setPositiveButton("确定", null)
                .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        finish();
                    }
                })
                .create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                String code = input.getText().toString().trim();
                                if (ACTIVATION_CODE.equals(code)) {
                                    preferences.edit()
                                            .putBoolean(PREF_ACTIVATED, true).apply();
                                    Toast.makeText(MainActivity.this,
                                            "激活成功，欢迎使用小云下载",
                                            Toast.LENGTH_SHORT).show();
                                    dialog.dismiss();
                                    recreate();
                                } else {
                                    Toast.makeText(MainActivity.this,
                                            "激活码不正确，请加入 QQ 群 " + QQ_GROUP + " 获取",
                                            Toast.LENGTH_LONG).show();
                                    input.selectAll();
                                    input.requestFocus();
                                }
                            }
                        });
            }
        });
        dialog.show();
    }

    private void resetActivation() {
        new AlertDialog.Builder(this)
                .setTitle("重置激活")
                .setMessage("确定要清除激活状态吗？\n下次启动需要重新输入激活码。")
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        preferences.edit().remove(PREF_ACTIVATED).apply();
                        Toast.makeText(MainActivity.this,
                                "已重置，下次启动需重新激活",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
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
                .setMessage("小云下载 Android v1.3.0\n\n"
                        + "支持搜索、单曲、歌手、歌单、榜单和每日推荐。\n"
                        + "激活码 / QQ 群：1002946359\n"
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
