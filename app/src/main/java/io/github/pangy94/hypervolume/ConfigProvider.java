package io.github.pangy94.hypervolume;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Binder;

import org.json.JSONException;

/**
 * Read-only configuration bridge for system_server.
 *
 * <p>The hook cannot read the app's private storage (SELinux), so it queries this provider
 * instead. The provider is exported because the caller is a different process, but every
 * request is checked against the caller uid.</p>
 */
public class ConfigProvider extends ContentProvider {

    @Override
    public boolean onCreate() {
        return true;
    }
    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        if (!Bridge.isTrustedCaller(Binder.getCallingUid())) {
            return null;
        }
        String json = ConfigStore.load(contextOrThrow()).toJson();
        MatrixCursor cursor = new MatrixCursor(new String[]{Bridge.KEY_JSON}, 1);
        cursor.addRow(new Object[]{json});
        return cursor;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!Bridge.isTrustedCaller(Binder.getCallingUid())) {
            return null;
        }
        if (Bridge.METHOD_HEARTBEAT.equals(method)) {
            String note = arg == null ? "" : arg;
            if (extras != null) {
                String fromJson = extras.getString("note");
                if (fromJson != null && !fromJson.isEmpty()) {
                    note = fromJson;
                }
            }
            ConfigStore.recordHeartbeat(contextOrThrow(), note);
            Bundle out = new Bundle();
            out.putBoolean("ok", true);
            out.putString("module", Bridge.VERSION_NAME);
            return out;
        }
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd.multivol.config";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read-only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only");
    }

    private android.content.Context contextOrThrow() {
        android.content.Context ctx = getContext();
        if (ctx == null) {
            throw new IllegalStateException("no context");
        }
        return ctx;
    }
}
