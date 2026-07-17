package com.dogu.tcpchat;

public class ChatMessage {
    public static final int TYPE_ME = 0;
    public static final int TYPE_OTHER = 1;
    public static final int TYPE_INFO = 2;

    public String id;       // server'dan gelen mesaj id'si (bizim mesajlarımız için, ACK sonrası set edilir)
    public String sender;
    public String text;
    public int type;
    public boolean isRead;

    public ChatMessage(String id, String sender, String text, int type) {
        this.id = id;
        this.sender = sender;
        this.text = text;
        this.type = type;
        this.isRead = false;
    }
}