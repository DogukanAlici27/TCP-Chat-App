package com.dogu.tcpchat;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private final List<ChatMessage> messages;

    public ChatAdapter(List<ChatMessage> messages) {
        this.messages = messages;
    }

    @Override
    public int getItemViewType(int position) {
        return messages.get(position).type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());

        if (viewType == ChatMessage.TYPE_ME) {
            View v = inflater.inflate(R.layout.item_message_me, parent, false);
            return new MeViewHolder(v);
        } else if (viewType == ChatMessage.TYPE_OTHER) {
            View v = inflater.inflate(R.layout.item_message_other, parent, false);
            return new OtherViewHolder(v);
        } else {
            View v = inflater.inflate(R.layout.item_message_info, parent, false);
            return new InfoViewHolder(v);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage msg = messages.get(position);

        if (holder instanceof MeViewHolder) {
            MeViewHolder h = (MeViewHolder) holder;
            h.messageText.setText(msg.text);
            h.statusText.setText(msg.isRead ? "✓✓ Okundu" : "Gönderildi");

        } else if (holder instanceof OtherViewHolder) {
            OtherViewHolder h = (OtherViewHolder) holder;
            h.senderText.setText(msg.sender);
            h.messageText.setText(msg.text);

        } else if (holder instanceof InfoViewHolder) {
            InfoViewHolder h = (InfoViewHolder) holder;
            h.infoText.setText(msg.text);
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static class MeViewHolder extends RecyclerView.ViewHolder {
        TextView messageText;
        TextView statusText;

        MeViewHolder(View itemView) {
            super(itemView);
            messageText = itemView.findViewById(R.id.messageText);
            statusText = itemView.findViewById(R.id.statusText);
        }
    }

    static class OtherViewHolder extends RecyclerView.ViewHolder {
        TextView senderText;
        TextView messageText;

        OtherViewHolder(View itemView) {
            super(itemView);
            senderText = itemView.findViewById(R.id.senderText);
            messageText = itemView.findViewById(R.id.messageText);
        }
    }

    static class InfoViewHolder extends RecyclerView.ViewHolder {
        TextView infoText;

        InfoViewHolder(View itemView) {
            super(itemView);
            infoText = itemView.findViewById(R.id.infoText);
        }
    }
}