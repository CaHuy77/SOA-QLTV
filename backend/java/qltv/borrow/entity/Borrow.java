// backend/java/qltv/borrow/entity/Borrow.java
package qltv.borrow.entity;

import jakarta.persistence.*;
import qltv.borrow.enums.BorrowStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Phiếu mượn (bảng borrows). Mỗi phiếu có một hoặc nhiều dòng sách (BorrowItem). */
@Entity
@Table(name = "borrows")
public class Borrow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reader_id", nullable = false)
    private Long readerId;

    // Thủ thư lập phiếu: accounts.id
    @Column(name = "librarian_id", nullable = false)
    private Long librarianId;

    @Column(name = "borrow_date", nullable = false)
    private LocalDate borrowDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BorrowStatus status = BorrowStatus.BORROWING;

    @OneToMany(mappedBy = "borrow", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BorrowItem> items = new ArrayList<>();

    /** Thêm một dòng sách và gắn hai chiều để JPA ghi đúng borrow_id. */
    public void addItem(BorrowItem item) {
        item.setBorrow(this);
        items.add(item);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getReaderId() {
        return readerId;
    }

    public void setReaderId(Long readerId) {
        this.readerId = readerId;
    }

    public Long getLibrarianId() {
        return librarianId;
    }

    public void setLibrarianId(Long librarianId) {
        this.librarianId = librarianId;
    }

    public LocalDate getBorrowDate() {
        return borrowDate;
    }

    public void setBorrowDate(LocalDate borrowDate) {
        this.borrowDate = borrowDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public BorrowStatus getStatus() {
        return status;
    }

    public void setStatus(BorrowStatus status) {
        this.status = status;
    }

    public List<BorrowItem> getItems() {
        return items;
    }

    public void setItems(List<BorrowItem> items) {
        this.items = items;
    }
}
