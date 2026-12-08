/*
    This file is part of XPrivacyLua.

    XPrivacyLua is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    XPrivacyLua is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with XPrivacyLua.  If not, see <http://www.gnu.org/licenses/>.

    Copyright 2017-2019 Marcel Bokhorst (M66B)
 */

package eu.faircode.xlua;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

// Zugriffsprotokoll (NG): was eine App (oder alle Apps) abgefragt hat, wann, wie oft, und welcher Wert ersetzt wurde.
// XLua meldet nur eingeschränkte Zugriffe (Hooks laufen nur für eingeschränkte Gruppen), darum gibt es keinen Status „erlaubt“.
public class ActivityEvents extends ActivityBase {
    private static final String TAG = "XLua.Events";

    static final String EXTRA_PACKAGE = "packageName";
    static final String EXTRA_UID = "uid";
    static final String EXTRA_LABEL = "label";

    private String packageName;
    private int uid;
    private TextView tvEmpty;
    private final AdapterEvent adapter = new AdapterEvent();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    static Intent intent(Context context, String packageName, int uid, String label) {
        Intent intent = new Intent(context, ActivityEvents.class);
        if (packageName != null) {
            intent.putExtra(EXTRA_PACKAGE, packageName);
            intent.putExtra(EXTRA_UID, uid);
            intent.putExtra(EXTRA_LABEL, label);
        }
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.events);

        packageName = getIntent().getStringExtra(EXTRA_PACKAGE);
        uid = getIntent().getIntExtra(EXTRA_UID, -1);

        getSupportActionBar().setTitle(R.string.menu_events);
        getSupportActionBar().setSubtitle(packageName == null
                ? getString(R.string.title_events_all)
                : getIntent().getStringExtra(EXTRA_LABEL));
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        tvEmpty = findViewById(R.id.tvEmpty);
        RecyclerView rvEvents = findViewById(R.id.rvEvents);
        rvEvents.setLayoutManager(new LinearLayoutManager(this));
        rvEvents.setAdapter(adapter);
        adapter.showApp = (packageName == null);

        load();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.events, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == android.R.id.home) {
            finish();
            return true;
        } else if (itemId == R.id.menu_events_refresh) {
            load();
            return true;
        } else if (itemId == R.id.menu_events_clear) {
            executor.submit(new Runnable() {
                @Override
                public void run() {
                    try {
                        Bundle args = new Bundle();
                        if (packageName != null) {
                            args.putString("packageName", packageName);
                            args.putInt("uid", uid);
                        }
                        getContentResolver().call(XProvider.getURI(), "xlua", "clearEvents", args);
                    } catch (Throwable ex) {
                        Log.e(TAG, Log.getStackTraceString(ex));
                    }
                    load();
                }
            });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void load() {
        executor.submit(new Runnable() {
            @Override
            public void run() {
                final List<Event> events = new ArrayList<>();
                boolean available = false;
                Cursor cursor = null;
                try {
                    String[] selection = (packageName == null ? null : new String[]{packageName, Integer.toString(uid)});
                    cursor = getContentResolver().query(XProvider.getURI(), new String[]{"xlua.getEvents"}, null, selection, null);
                    // null: der Provider im Systemprozess ist noch die Fassung vor dem Update (bis zum Neustart des Geräts)
                    available = (cursor != null);
                    while (cursor != null && cursor.moveToNext()) {
                        Event event = new Event();
                        event.packageName = cursor.getString(0);
                        event.uid = cursor.getInt(1);
                        event.hook = cursor.getString(2);
                        event.group = cursor.getString(3);
                        event.first = cursor.getLong(4);
                        event.last = cursor.getLong(5);
                        event.count = cursor.getInt(6);
                        event.oldValue = cursor.getString(8);
                        event.newValue = cursor.getString(9);
                        events.add(event);
                    }
                } catch (Throwable ex) {
                    Log.e(TAG, Log.getStackTraceString(ex));
                } finally {
                    if (cursor != null)
                        cursor.close();
                }

                final boolean ok = available;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed())
                            return;
                        adapter.set(events);
                        tvEmpty.setText(ok ? R.string.title_events_empty : R.string.title_events_reboot);
                        tvEmpty.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
                        getSupportActionBar().setSubtitle((packageName == null
                                ? getString(R.string.title_events_all)
                                : getIntent().getStringExtra(EXTRA_LABEL)) +
                                " · " + getString(R.string.title_events_count, events.size()));
                    }
                });
            }
        });
    }

    private static class Event {
        String packageName;
        int uid;
        String hook;
        String group;
        long first;
        long last;
        int count;
        String oldValue;
        String newValue;
    }

    private static class AdapterEvent extends RecyclerView.Adapter<AdapterEvent.ViewHolder> {
        boolean showApp = true;
        private List<Event> events = new ArrayList<>();
        private final Map<String, String> labels = new HashMap<>();

        static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView tvTitle;
            final TextView tvDetail;
            final TextView tvValue;

            ViewHolder(View itemView) {
                super(itemView);
                tvTitle = itemView.findViewById(R.id.tvTitle);
                tvDetail = itemView.findViewById(R.id.tvDetail);
                tvValue = itemView.findViewById(R.id.tvValue);
            }
        }

        void set(List<Event> events) {
            this.events = events;
            notifyDataSetChanged();
        }

        @Override
        public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new ViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.event, parent, false));
        }

        @Override
        public void onBindViewHolder(ViewHolder holder, int position) {
            Context context = holder.itemView.getContext();
            Event event = events.get(position);

            String group = groupTitle(context, event.group);
            holder.tvTitle.setText(showApp ? label(context, event.packageName) + " · " + group : group);

            // Funktion ohne Sammlungsvorsatz („Privacy.“), Zeitpunkt, Anzahl
            String hook = event.hook;
            int dot = hook.indexOf('.');
            if (dot > 0 && dot < hook.length() - 1)
                hook = hook.substring(dot + 1);
            String when = DateUtils.formatDateTime(context, event.last,
                    DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH);
            StringBuilder detail = new StringBuilder();
            detail.append(hook).append('\n').append(when);
            if (event.count > 1)
                detail.append(" · ").append(context.getString(R.string.title_event_times, event.count))
                        .append(" ").append(context.getString(R.string.title_event_since,
                                DateUtils.formatDateTime(context, event.first, DateUtils.FORMAT_SHOW_TIME)));
            holder.tvDetail.setText(detail);

            String value = value(context, event);
            holder.tvValue.setText(value);
            holder.tvValue.setVisibility(value == null ? View.GONE : View.VISIBLE);
        }

        @Override
        public int getItemCount() {
            return events.size();
        }

        private static String value(Context context, Event event) {
            String o = shorten(event.oldValue);
            String n = shorten(event.newValue);
            if (o == null && n == null)
                return null;
            if (n != null && !n.equals(o))
                return context.getString(R.string.title_event_value_replaced, o == null ? "–" : o, n);
            return context.getString(R.string.title_event_value, o != null ? o : n);
        }

        private static String shorten(String value) {
            if (value == null || value.isEmpty())
                return null;
            return (value.length() > 200 ? value.substring(0, 200) + "…" : value);
        }

        private String label(Context context, String packageName) {
            String label = labels.get(packageName);
            if (label == null) {
                try {
                    PackageManager pm = context.getPackageManager();
                    label = pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString();
                } catch (Throwable ignored) {
                    label = packageName;
                }
                labels.put(packageName, label);
            }
            return label;
        }

        private static String groupTitle(Context context, String group) {
            if (group == null)
                return "?";
            String name = group.toLowerCase().replaceAll("[^a-z]", "_");
            int resId = context.getResources().getIdentifier("group_" + name, "string", context.getPackageName());
            return (resId == 0 ? group : context.getString(resId));
        }
    }
}
