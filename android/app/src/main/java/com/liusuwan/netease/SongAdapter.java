package com.liusuwan.netease;

import android.content.res.ColorStateList;
import android.util.SparseBooleanArray;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 歌曲列表适配器：控制行内文字颜色 / 字号 / 复选框强调色，跟随主题变化。
 * 勾选状态由适配器自己维护：只有点复选框才会勾选，点行内其他区域用于预览。
 */
public class SongAdapter extends BaseAdapter {

    private final List<Song> songs = new ArrayList<Song>();
    private final SparseBooleanArray checked = new SparseBooleanArray();
    private Appearance.Palette palette;
    private float scale;

    public SongAdapter(Appearance.Palette palette, float scale) {
        this.palette = palette;
        this.scale = scale;
    }

    public void setPalette(Appearance.Palette palette, float scale) {
        this.palette = palette;
        this.scale = scale;
        notifyDataSetChanged();
    }

    public void setSongs(List<Song> loaded) {
        songs.clear();
        checked.clear();
        if (loaded != null) {
            songs.addAll(loaded);
        }
        notifyDataSetChanged();
    }

    public boolean isChecked(int position) {
        return checked.get(position, false);
    }

    public void setAll(boolean value) {
        checked.clear();
        if (value) {
            for (int i = 0; i < songs.size(); i++) {
                checked.put(i, true);
            }
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return songs.size();
    }

    @Override
    public Song getItem(int position) {
        return songs.get(position);
    }

    @Override
    public long getItemId(int position) {
        return songs.get(position).id;
    }

    @Override
    public View getView(final int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_song, parent, false);
        }
        Song song = songs.get(position);
        TextView name = (TextView) view.findViewById(R.id.row_name);
        TextView meta = (TextView) view.findViewById(R.id.row_meta);
        CheckBox check = (CheckBox) view.findViewById(R.id.row_check);

        name.setText(song.name == null ? "" : song.name);
        meta.setText(buildMeta(song));
        name.setTextColor(palette.text);
        meta.setTextColor(palette.textMuted);
        name.setTextSize(16f * scale);
        meta.setTextSize(13f * scale);
        view.setBackgroundColor(palette.panelBg);
        check.setButtonTintList(ColorStateList.valueOf(palette.accent));
        check.setChecked(checked.get(position, false));
        check.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checked.put(position, !checked.get(position, false));
                notifyDataSetChanged();
            }
        });
        return view;
    }

    private static String buildMeta(Song song) {
        StringBuilder meta = new StringBuilder();
        if (song.artists != null) {
            meta.append(song.artists);
        }
        if (song.album != null && song.album.length() > 0) {
            if (meta.length() > 0) {
                meta.append(" · ");
            }
            meta.append(song.album);
        }
        if (song.fee != null && song.fee.length() > 0) {
            if (meta.length() > 0) {
                meta.append(" · ");
            }
            meta.append(song.fee);
        }
        return meta.toString();
    }
}
