package com.example.adminapp.adapters;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.FlaggedImageItem;
import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FlaggedImageAdapter extends RecyclerView.Adapter<FlaggedImageAdapter.ImageVH> {

    public interface OnDeleteClickListener {
        void onDelete(FlaggedImageItem item);
    }

    private final List<FlaggedImageItem> items = new ArrayList<>();
    private final Set<String> revealedIds = new HashSet<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());
    private final ExecutorService decodeExecutor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache = new LruCache<>(24);
    private final OnDeleteClickListener deleteListener;

    public FlaggedImageAdapter(OnDeleteClickListener deleteListener) {
        this.deleteListener = deleteListener;
    }

    public void setImages(List<FlaggedImageItem> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ImageVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_flagged_image, parent, false);
        return new ImageVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ImageVH holder, int position) {
        FlaggedImageItem item = items.get(position);
        Context ctx = holder.itemView.getContext();
        String key = item.getId() != null ? item.getId() : String.valueOf(item.getTimestamp());

        holder.tvSource.setText(item.getSource() + " • " + item.getFileName());
        holder.tvScore.setText("Risk " + item.getRiskScore() + "%");
        holder.tvReason.setText(item.getReason());
        holder.tvTime.setText(item.getTimestamp() > 0 ? timeFormat.format(new Date(item.getTimestamp())) : "");

        boolean revealed = revealedIds.contains(key);
        holder.overlayHidden.setVisibility(revealed ? View.GONE : View.VISIBLE);
        holder.btnToggleReveal.setText(revealed ? "Hide" : "Reveal");

        holder.btnToggleReveal.setOnClickListener(v -> {
            if (revealedIds.contains(key)) revealedIds.remove(key);
            else revealedIds.add(key);
            notifyItemChanged(holder.getBindingAdapterPosition());
        });

        holder.btnDelete.setOnClickListener(v -> {
            if (deleteListener != null) deleteListener.onDelete(item);
        });

        holder.ivThumb.setTag(key);
        if (revealed && !TextUtils.isEmpty(item.getImageData())) {
            Bitmap cached = cache.get(key);
            if (cached != null && !cached.isRecycled()) {
                holder.ivThumb.setImageBitmap(cached);
                holder.ivThumb.setOnClickListener(v -> showFullScreen(ctx, cached));
            } else {
                holder.ivThumb.setImageBitmap(null);
                decodeExecutor.execute(() -> {
                    try {
                        byte[] bytes = Base64.decode(item.getImageData(), Base64.DEFAULT);
                        Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                        if (bmp != null) {
                            cache.put(key, bmp);
                            mainHandler.post(() -> {
                                if (key.equals(holder.ivThumb.getTag())) {
                                    holder.ivThumb.setImageBitmap(bmp);
                                    holder.ivThumb.setOnClickListener(v -> showFullScreen(ctx, bmp));
                                }
                            });
                        }
                    } catch (Exception ignored) {}
                });
            }
        } else {
            holder.ivThumb.setImageBitmap(null);
            holder.ivThumb.setOnClickListener(null);
        }
    }

    private void showFullScreen(Context ctx, Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return;
        Dialog d = new Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ImageView iv = new ImageView(ctx);
        iv.setImageBitmap(bmp);
        iv.setBackgroundColor(0xFF000000);
        iv.setOnClickListener(v -> d.dismiss());
        d.setContentView(iv);
        d.show();
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class ImageVH extends RecyclerView.ViewHolder {
        final TextView tvSource, tvScore, tvReason, tvTime;
        final ImageView ivThumb;
        final View overlayHidden;
        final MaterialButton btnToggleReveal, btnDelete;

        ImageVH(@NonNull View v) {
            super(v);
            tvSource = v.findViewById(R.id.tvFlaggedSource);
            tvScore = v.findViewById(R.id.tvFlaggedScore);
            tvReason = v.findViewById(R.id.tvFlaggedReason);
            tvTime = v.findViewById(R.id.tvFlaggedTime);
            ivThumb = v.findViewById(R.id.ivFlaggedThumb);
            overlayHidden = v.findViewById(R.id.overlayFlaggedHidden);
            btnToggleReveal = v.findViewById(R.id.btnToggleReveal);
            btnDelete = v.findViewById(R.id.btnDeleteFlagged);
        }
    }
}
