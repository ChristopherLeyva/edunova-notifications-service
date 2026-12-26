package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

public class InboxCounts {

    public InboxCounts() {}

    private long total;
    private long unread;
    private long read;

    public InboxCounts(long total,long unread,long read) {
        this.total = total;
        this.unread = unread;
        this.read = read;
    }

    public long getTotal() { return total; }
    public void setTotal(long total) { this.total = total; }

    public long getUnread() { return unread; }
    public void setUnread(long unread) { this.unread = unread; }

    public long getRead() { return read; }
    public void setRead(long read) { this.read = read; }
}
