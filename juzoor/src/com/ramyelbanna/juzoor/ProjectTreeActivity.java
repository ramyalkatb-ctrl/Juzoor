package com.ramyelbanna.juzoor;

import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.ramyelbanna.juzoor.core.JuzoorFiles;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.engine.ConversionEngine;
import com.ramyelbanna.juzoor.engine.ConversionResult;
import com.ramyelbanna.juzoor.engine.ProjectTreePager;
import com.ramyelbanna.juzoor.engine.ZipUtil;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 5.0.0 lazy project tree.
 *
 * <p>The screen never walks the whole recovered project. It lists one folder
 * page at a time and inserts a folder's immediate children only when the user
 * opens it. A recycling {@link RecyclerView} keeps the view count constant, so
 * a 20,000+ file project opens instantly. Long-press opens the file actions
 * (open, rename, delete, copy path, share).</p>
 */
public class ProjectTreeActivity extends BaseActivity {

    public static final String EXTRA_PROJECT = "project";
    public static final String EXTRA_FILE = "file";
    /** One folder page. Keeping this small bounds the rows held in memory. */
    private static final int PAGE_SIZE = ProjectTreePager.DEFAULT_PAGE_SIZE;

    private final ProjectTreePager pager = new ProjectTreePager(PAGE_SIZE);
    private File project;
    private File root;
    private ZoomRecyclerView list;
    private TreeAdapter adapter;
    private TextView pathLabel;
    private TextView status;
    private float zoom = 1.0f;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        String projectPath = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_PROJECT);
        ConversionResult result = ConversionService.getLastResult();
        if ((projectPath == null || projectPath.isEmpty()) && result != null && result.outputDir != null) {
            projectPath = result.outputDir.getAbsolutePath();
        }
        this.project = projectPath == null ? null : new File(projectPath);
        String filePath = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_FILE);
        this.root = filePath != null && new File(filePath).isDirectory()
                ? new File(filePath) : this.project;
        buildUi();
        if (root != null && root.isDirectory()) loadRoot();
    }

    private void buildUi() {
        LinearLayout rootView = Ui.column(this);
        rootView.setBackgroundColor(Ui.bg());
        int pad = Ui.dp(this, 14.0f);
        rootView.setPadding(pad, Ui.dp(this, 12.0f), pad, Ui.dp(this, 8.0f));

        LinearLayout bar = Ui.row(this);
        TextView back = Ui.text(this, "‹", 30.0f, Ui.GOLD, true);
        back.setPadding(Ui.dp(this, 4.0f), 0, Ui.dp(this, 12.0f), 0);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });
        bar.addView(back);
        bar.addView(Ui.text(this, getString(R.string.tree_title), 17.0f, Ui.text(), true),
                Ui.lp(0, -2, 1.0f));
        TextView search = Ui.chip(this, getString(R.string.search_title), Ui.GOLD);
        search.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(ProjectTreeActivity.this, GlobalSearchActivity.class);
                if (project != null) intent.putExtra(GlobalSearchActivity.EXTRA_PROJECT, project.getAbsolutePath());
                startActivity(intent);
            }
        });
        bar.addView(search);
        rootView.addView(bar);

        this.pathLabel = Ui.text(this, root == null ? "" : root.getAbsolutePath(), 10.0f, Ui.GOLD, false);
        this.pathLabel.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 6.0f));
        rootView.addView(this.pathLabel);

        if (project == null || !project.isDirectory()) {
            this.status = Ui.text(this, getString(R.string.tree_none), 13.0f, Ui.muted(), false);
            rootView.addView(this.status);
            setContentView(rootView);
            return;
        }

        LinearLayout tools = Ui.row(this);
        TextView zoomOut = Ui.chip(this, "A−", Ui.GOLD);
        zoomOut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setZoom(zoom - 0.1f);
            }
        });
        tools.addView(zoomOut);
        TextView zoomIn = Ui.chip(this, "A+", Ui.GOLD);
        LinearLayout.LayoutParams zlp = Ui.lp(-2, -2);
        zlp.setMarginStart(Ui.dp(this, 6.0f));
        zoomIn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setZoom(zoom + 0.1f);
            }
        });
        tools.addView(zoomIn, zlp);
        TextView rootButton = Ui.chip(this, getString(R.string.tree_root), Ui.GOLD);
        LinearLayout.LayoutParams rlp = Ui.lp(-2, -2);
        rlp.setMarginStart(Ui.dp(this, 6.0f));
        rootButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                root = project;
                loadRoot();
            }
        });
        tools.addView(rootButton, rlp);
        TextView assets = Ui.chip(this, getString(R.string.assets_title), Ui.GOLD);
        LinearLayout.LayoutParams alp = Ui.lp(-2, -2);
        alp.setMarginStart(Ui.dp(this, 6.0f));
        assets.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(ProjectTreeActivity.this, AssetsViewerActivity.class);
                intent.putExtra(AssetsViewerActivity.EXTRA_PROJECT, project.getAbsolutePath());
                startActivity(intent);
            }
        });
        tools.addView(assets, alp);
        rootView.addView(tools);

        this.status = Ui.text(this, "", 10.0f, Ui.muted(), false);
        this.status.setPadding(0, Ui.dp(this, 6.0f), 0, Ui.dp(this, 4.0f));
        rootView.addView(this.status);

        this.list = new ZoomRecyclerView(this);
        this.list.setLayoutManager(new LinearLayoutManager(this));
        this.list.setHasFixedSize(true);
        this.list.setItemAnimator(null);
        this.list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        this.list.setBackgroundColor(Ui.bg());
        this.list.setOnScaleListener(new ZoomRecyclerView.ScaleListener() {
            @Override
            public void onScale(float factor) {
                setZoom(zoom * factor);
            }
        });
        this.adapter = new TreeAdapter();
        this.list.setAdapter(this.adapter);
        rootView.addView(this.list, Ui.lp(-1, 0, 1.0f));
        setContentView(rootView);
    }

    private void loadRoot() {
        if (root == null || !root.isDirectory()) return;
        ProjectTreePager.Page page = pager.page(root, 0);
        adapter.setNodes(nodes(page, 0, null));
        pathLabel.setText(root.getAbsolutePath());
        status.setText(getString(R.string.tree_lazy, adapter.getItemCount())
                + " · " + getString(R.string.tree_long_press));
        list.scrollToPosition(0);
    }

    private void toggle(Node node) {
        if (node == null) return;
        if (node.more) {
            loadMore(node);
            return;
        }
        if (!node.dir) {
            openFile(node);
            return;
        }
        int index = adapter.nodes.indexOf(node);
        if (index < 0) return;
        if (node.expanded) {
            int end = index + 1;
            while (end < adapter.nodes.size() && adapter.nodes.get(end).depth > node.depth) end++;
            for (int i = end - 1; i > index; i--) adapter.nodes.remove(i);
            node.expanded = false;
            node.offset = 0;
            adapter.notifyDataSetChanged();
            status.setText(getString(R.string.tree_lazy, adapter.getItemCount()));
            return;
        }
        ProjectTreePager.Page page = pager.page(node.file, 0);
        adapter.nodes.addAll(index + 1, nodes(page, node.depth + 1, node));
        node.offset = page.nextOffset;
        node.expanded = true;
        adapter.notifyItemRangeInserted(index + 1, page.entries.size()
                + (page.hasMore ? 1 : 0));
        status.setText(getString(R.string.tree_lazy, adapter.getItemCount()));
    }

    /** Appends the next page of a folder without dropping the previous rows. */
    private void loadMore(Node more) {
        int index = adapter.nodes.indexOf(more);
        if (index < 0) return;
        adapter.nodes.remove(index);
        ProjectTreePager.Page page;
        int depth;
        if (more.parent == null) {
            page = pager.page(root, more.offset);
            depth = 0;
        } else {
            page = pager.page(more.parent.file, more.offset);
            depth = more.parent.depth + 1;
            more.parent.offset = page.nextOffset;
        }
        adapter.nodes.addAll(index, nodes(page, depth, more.parent));
        adapter.notifyDataSetChanged();
        status.setText(getString(R.string.tree_lazy, adapter.getItemCount()));
    }

    /**
     * Converts one pager result into UI rows and adds a synthetic "show more"
     * row when the folder still has entries beyond this page.
     */
    private List<Node> nodes(ProjectTreePager.Page page, int depth, Node parent) {
        List<Node> out = new ArrayList<>(page.entries.size() + 1);
        for (ProjectTreePager.Entry entry : page.entries) {
            Node n = new Node();
            n.file = entry.file;
            n.name = entry.name;
            n.dir = entry.directory;
            n.depth = depth;
            n.parent = parent;
            out.add(n);
        }
        if (page.hasMore) {
            Node more = new Node();
            more.file = parent == null ? root : parent.file;
            more.dir = false;
            more.more = true;
            more.parent = parent;
            more.offset = page.nextOffset;
            more.depth = depth;
            more.name = getString(R.string.tree_more, page.total - page.nextOffset);
            out.add(more);
        }
        return out;
    }

    private void openFile(Node node) {
        openFile(node, null);
    }

    /**
     * 5.1.0 - opening a file uses a shared-element transition from the tree
     * row to the editor surface.  When no source view exists (for example a
     * programmatic open) it falls back to the normal activity transition.
     */
    private void openFile(Node node, View source) {
        if (node == null || node.dir) return;
        Intent intent = new Intent(this, CodeEditorActivity.class);
        intent.putExtra(CodeEditorActivity.EXTRA_FILE, node.file.getAbsolutePath());
        if (project != null) intent.putExtra(CodeEditorActivity.EXTRA_PROJECT, project.getAbsolutePath());
        if (source != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            String name = "juzoor_editor_" + Math.abs(node.file.getAbsolutePath().hashCode());
            source.setTransitionName(name);
            intent.putExtra(CodeEditorActivity.EXTRA_TRANSITION, name);
            ActivityOptions options = ActivityOptions.makeSceneTransitionAnimation(this, source, name);
            startActivity(intent, options.toBundle());
        } else {
            startActivity(intent);
        }
        LogManager.d("Tree opened: " + node.file.getAbsolutePath());
    }

    /** Long-press actions for a row. */
    private void showNodeMenu(final Node node) {
        if (node == null || node.more) return;
        final String[] actions = {
                getString(R.string.tree_action_open),
                getString(R.string.tree_action_rename),
                getString(R.string.tree_action_delete),
                getString(R.string.tree_action_copy_path),
                getString(R.string.tree_action_share)
        };
        new AlertDialog.Builder(this)
                .setTitle(node.name)
                .setItems(actions, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LogManager.i(getString(R.string.tree_action_log, actions[which], node.name));
                        if (which == 0) {
                            toggle(node);
                        } else if (which == 1) {
                            renameDialog(node);
                        } else if (which == 2) {
                            deleteDialog(node);
                        } else if (which == 3) {
                            copyPath(node);
                        } else {
                            shareNode(node);
                        }
                    }
                })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }

    private void renameDialog(final Node node) {
        if (node.file == null || !isInsideProject(node.file)) return;
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(node.file.getName());
        input.setSelectAllOnFocus(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        int pad = Ui.dp(this, 18.0f);
        input.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.tree_rename_title))
                .setView(input)
                .setPositiveButton(getString(R.string.common_save), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim();
                        rename(node, name);
                    }
                })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }

    private void rename(Node node, String name) {
        if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.equals(".")
                || name.equals("..")) {
            toast(getString(R.string.tree_rename_invalid));
            return;
        }
        File target = new File(node.file.getParentFile(), name);
        if (target.exists()) {
            toast(getString(R.string.tree_rename_exists));
            return;
        }
        if (node.file.renameTo(target)) {
            LogManager.s(getString(R.string.tree_renamed, node.name, name));
            root = project;
            loadRoot();
            toast(getString(R.string.tree_renamed, node.name, name));
        } else {
            toast(getString(R.string.err_save));
            LogManager.e("Rename failed: " + node.file.getAbsolutePath());
        }
    }

    private void deleteDialog(final Node node) {
        if (node.file == null || !isInsideProject(node.file)) {
            toast(getString(R.string.tree_delete_root));
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.tree_delete_title))
                .setMessage(getString(R.string.tree_delete_message, node.name))
                .setPositiveButton(getString(R.string.tree_action_delete),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                ZipUtil.deleteRecursive(node.file);
                                LogManager.w(getString(R.string.tree_deleted, node.name));
                                root = project;
                                loadRoot();
                                toast(getString(R.string.tree_deleted, node.name));
                            }
                        })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }

    private void copyPath(Node node) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        String path = node.file.getAbsolutePath();
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.tree_title), path));
        toast(getString(R.string.tree_path_copied));
        LogManager.i(getString(R.string.tree_path_copied) + ": " + path);
    }

    private void shareNode(final Node node) {
        if (!node.dir) {
            shareFile(node.file);
            return;
        }
        // Zipping a whole recovered project can take a while, so it runs off
        // the UI thread and only the chooser is launched on the main thread.
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File dir = new File(getCacheDir(), "export");
                    if (!dir.exists()) dir.mkdirs();
                    final File target = new File(dir, node.file.getName() + ".zip");
                    ZipUtil.zipDirectory(node.file, target);
                    LogManager.i("Tree shared folder as ZIP: " + target.getName());
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            shareFile(target);
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            toast(getString(R.string.err_save));
                            LogManager.e("Share failed: " + t);
                        }
                    });
                }
            }
        }, "juzoor-share").start();
    }

    private void shareFile(File target) {
        try {
            startActivity(Intent.createChooser(
                    JuzoorFiles.shareIntent(this, target, getString(R.string.tree_action_share)),
                    getString(R.string.tree_action_share)));
        } catch (Throwable t) {
            toast(getString(R.string.err_save));
            LogManager.e("Share failed: " + t);
        }
    }

    /** True only for entries below the recovered project root. */
    private boolean isInsideProject(File file) {
        try {
            if (file == null || project == null) return false;
            String base = project.getCanonicalPath();
            String path = file.getCanonicalPath();
            return path.startsWith(base + File.separator) && !path.equals(base);
        } catch (Throwable t) {
            return false;
        }
    }

    private void setZoom(float value) {
        zoom = Math.max(0.75f, Math.min(1.6f, value));
        adapter.notifyDataSetChanged();
        status.setText(String.format(Locale.US, "%.0f%% · %s", zoom * 100,
                getString(R.string.tree_lazy, adapter.getItemCount())));
    }

    private static final class Node {
        File file;
        String name;
        boolean dir;
        boolean expanded;
        boolean more;
        int depth;
        int offset;
        Node parent;
    }

    private final class TreeAdapter extends RecyclerView.Adapter<TreeHolder> {
        final List<Node> nodes = new ArrayList<>();

        void setNodes(List<Node> value) {
            nodes.clear();
            nodes.addAll(value);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public TreeHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = Ui.row(ProjectTreeActivity.this);
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setPadding(Ui.dp(ProjectTreeActivity.this, 8.0f),
                    Ui.dp(ProjectTreeActivity.this, 7.0f),
                    Ui.dp(ProjectTreeActivity.this, 8.0f),
                    Ui.dp(ProjectTreeActivity.this, 7.0f));
            row.setBackground(Ui.round(Ui.surface(), Ui.dp(ProjectTreeActivity.this, 8.0f)));
            TextView arrow = Ui.text(ProjectTreeActivity.this, "", 14.0f, Ui.GOLD, true);
            row.addView(arrow);
            TextView name = Ui.text(ProjectTreeActivity.this, "", 13.0f, Ui.text(), false);
            name.setTypeface(Typeface.MONOSPACE);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            LinearLayout.LayoutParams nlp = Ui.lp(0, -2, 1.0f);
            nlp.setMarginStart(Ui.dp(ProjectTreeActivity.this, 6.0f));
            row.addView(name, nlp);
            TextView meta = Ui.text(ProjectTreeActivity.this, "", 9.0f, Ui.muted(), false);
            row.addView(meta);
            return new TreeHolder(row, arrow, name, meta);
        }

        @Override
        public void onBindViewHolder(@NonNull TreeHolder holder, int position) {
            final Node n = nodes.get(position);
            holder.name.setText(n.name);
            holder.name.setTextSize(13.0f * zoom);
            holder.meta.setTextSize(9.0f * zoom);
            holder.arrow.setText(n.more ? "+" : n.dir ? (n.expanded ? "▾" : "▸") : "·");
            holder.arrow.setTextSize(14.0f * zoom);
            holder.meta.setText(n.more ? "" : n.dir ? getString(R.string.fm_folder)
                    : ConversionEngine.human(n.file.length()));
            int left = Ui.dp(ProjectTreeActivity.this, 8.0f)
                    + Ui.dp(ProjectTreeActivity.this, 14.0f) * Math.min(16, n.depth);
            holder.itemView.setPadding(left, Ui.dp(ProjectTreeActivity.this, 7.0f),
                    Ui.dp(ProjectTreeActivity.this, 8.0f),
                    Ui.dp(ProjectTreeActivity.this, 7.0f));
            holder.itemView.setBackground(Ui.round(n.dir || n.more ? Ui.surface2() : Ui.surface(),
                    Ui.dp(ProjectTreeActivity.this, 8.0f)));
            holder.name.setTextColor(n.more ? Ui.GOLD : Ui.text());
            holder.itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (!n.dir && !n.more) openFile(n, view);
                    else toggle(n);
                }
            });
            holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View view) {
                    showNodeMenu(n);
                    return true;
                }
            });
        }

        @Override
        public int getItemCount() {
            return nodes.size();
        }
    }

    private static final class TreeHolder extends RecyclerView.ViewHolder {
        final TextView arrow;
        final TextView name;
        final TextView meta;

        TreeHolder(LinearLayout row, TextView arrow, TextView name, TextView meta) {
            super(row);
            this.arrow = arrow;
            this.name = name;
            this.meta = meta;
        }
    }

    /** A RecyclerView that understands the two-finger pinch gesture. */
    private static final class ZoomRecyclerView extends RecyclerView {
        interface ScaleListener {
            void onScale(float factor);
        }

        private ScaleListener listener;
        private final ScaleGestureDetector detector;

        ZoomRecyclerView(Context context) {
            super(context);
            detector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector d) {
                    if (listener != null) {
                        listener.onScale(d.getScaleFactor());
                        return true;
                    }
                    return false;
                }
            });
        }

        void setOnScaleListener(ScaleListener l) {
            this.listener = l;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            detector.onTouchEvent(ev);
            return super.onTouchEvent(ev);
        }
    }
}
