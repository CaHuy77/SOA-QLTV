package qltv.borrow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Cấu hình chính sách mượn trả / đặt cọc. */
@Component
@ConfigurationProperties(prefix = "app.borrow")
public class BorrowProperties {

    private int loanDays = 14;
    private int maxActiveItems = 5;
    private long depositPerItem = 100000L;
    private long lateFeePerDay = 5000L;
    private int pendingExpireHours = 24;

    public int getLoanDays() {
        return loanDays;
    }

    public void setLoanDays(int loanDays) {
        this.loanDays = loanDays;
    }

    public int getMaxActiveItems() {
        return maxActiveItems;
    }

    public void setMaxActiveItems(int maxActiveItems) {
        this.maxActiveItems = maxActiveItems;
    }

    public long getDepositPerItem() {
        return depositPerItem;
    }

    public void setDepositPerItem(long depositPerItem) {
        this.depositPerItem = depositPerItem;
    }

    public long getLateFeePerDay() {
        return lateFeePerDay;
    }

    public void setLateFeePerDay(long lateFeePerDay) {
        this.lateFeePerDay = lateFeePerDay;
    }

    public int getPendingExpireHours() {
        return pendingExpireHours;
    }

    public void setPendingExpireHours(int pendingExpireHours) {
        this.pendingExpireHours = pendingExpireHours;
    }
}
