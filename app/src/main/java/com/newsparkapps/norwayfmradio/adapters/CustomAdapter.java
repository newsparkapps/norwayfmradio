package com.newsparkapps.norwayfmradio.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.newsparkapps.norwayfmradio.R;
import com.newsparkapps.norwayfmradio.RadioManager;
import com.newsparkapps.norwayfmradio.models.RadioStation;

import java.util.List;

public class CustomAdapter extends RecyclerView.Adapter<CustomAdapter.MyViewHolder> {

    private final Context context;
    private final List<RadioStation> shoutcasts;
    private final RadioManager radioManager;

    /* -------------------- CONSTRUCTOR -------------------- */

    public CustomAdapter(@NonNull Context context,
                         @NonNull List<RadioStation> shoutcasts,
                         @NonNull String from) {

        this.context = context;
        this.shoutcasts = shoutcasts;
        this.radioManager = RadioManager.with(context);
    }

    /* -------------------- VIEW HOLDER -------------------- */

    static class MyViewHolder extends RecyclerView.ViewHolder {

        final TextView name;
        final ImageView icon;

        MyViewHolder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.name);
            icon = itemView.findViewById(R.id.imageView);
        }
    }

    /* -------------------- ADAPTER METHODS -------------------- */

    @NonNull
    @Override
    public MyViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.cards_layout, parent, false);
        return new MyViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull MyViewHolder holder,
            int position) {

        RadioStation item = shoutcasts.get(position);

        holder.name.setText(item.getName());

        if (item.getImage() != null && !item.getImage().isEmpty()) {
            Glide.with(context)
                    .load(item.getImage())
                    .placeholder(R.drawable.norway_fm_radio_logo)
                    .error(R.drawable.norway_fm_radio_logo)
                    .into(holder.icon);
        } else {
            holder.icon.setImageResource(R.drawable.norway_fm_radio_logo);
        }

        holder.itemView.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();

            if (currentPosition == RecyclerView.NO_POSITION) {
                return;
            }

            onRadioClicked(currentPosition);
        });
    }

    public void onRadioClicked(int position) {

        if (shoutcasts == null ||
                position < 0 ||
                position >= shoutcasts.size()) {
            return;
        }

        radioManager.setQueueAndPlay(shoutcasts, position);

        Toast.makeText(
                context,
                "Loading...",
                Toast.LENGTH_SHORT
        ).show();
    }

    @Override
    public void onViewRecycled(@NonNull MyViewHolder holder) {
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return shoutcasts != null ? shoutcasts.size() : 0;
    }

    /* -------------------- CLICK HANDLER -------------------- */
    public void onRadioClicked(@NonNull RadioStation shoutcast) {
        radioManager.play(
                shoutcast.getName(),
                shoutcast.getImage(),
                shoutcast.getUrl()
        );
        radioManager.toggle();
        Toast.makeText(context, "Loading…", Toast.LENGTH_SHORT).show();
    }
}
