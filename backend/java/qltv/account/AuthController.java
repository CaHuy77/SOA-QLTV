package qltv.account;

import java.security.Principal;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import qltv.dashboard.DashboardService;

/**
 * Đăng nhập, đăng ký, quên mật khẩu,
 * thông tin cá nhân và trang chủ.
 */
@Controller
public class AuthController {

    private final AccountService accountService;
    private final DashboardService dashboardService;

    public AuthController(
            AccountService accountService,
            DashboardService dashboardService) {

        this.accountService = accountService;
        this.dashboardService = dashboardService;
    }

    // ---------- Đăng nhập ----------
    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("view", "login");
        return "index";
    }

    // ---------- Đăng ký ----------
    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("view", "register");
        return "index";
    }

    @PostMapping("/register")
    public String register(
            @RequestParam String username,
            @RequestParam String fullName,
            @RequestParam(required = false) String email,
            @RequestParam String readerCode,
            @RequestParam String password,
            @RequestParam String confirm,
            Model model) {

        try {
            accountService.register(
                    username,
                    fullName,
                    email,
                    password,
                    confirm,
                    readerCode
            );

            return "redirect:/login?registered";

        } catch (IllegalArgumentException e) {
            model.addAttribute("view", "register");
            model.addAttribute("error", e.getMessage());
            return "index";
        }
    }

    // ---------- Quên mật khẩu ----------
    @GetMapping("/forgot-password")
    public String forgotForm(Model model) {
        model.addAttribute("view", "forgot");
        return "index";
    }

    @PostMapping("/forgot-password")
    public String forgot(
            @RequestParam String username,
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam String confirm,
            Model model) {

        try {
            accountService.resetPassword(
                    username,
                    email,
                    password,
                    confirm
            );

            return "redirect:/login?reset";

        } catch (IllegalArgumentException e) {
            model.addAttribute("view", "forgot");
            model.addAttribute("error", e.getMessage());
            return "index";
        }
    }

    // ---------- Thông tin cá nhân ----------
    @GetMapping("/profile")
    public String profile(
            Principal principal,
            Model model) {

        Account acc = accountService.findByUsername(
                principal.getName()
        );

        model.addAttribute("view", "profile");
        model.addAttribute("account", acc);
        model.addAttribute(
                "reader",
                accountService.findReaderOf(acc)
        );

        return "index";
    }

    // ---------- Cập nhật thông tin cá nhân ----------
    @PostMapping("/profile")
    public String updateProfile(
            Principal principal,
            @RequestParam String fullName,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String address,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate birthDate,
            RedirectAttributes ra) {

        try {
            accountService.updateProfile(
                    principal.getName(),
                    fullName,
                    email,
                    phone,
                    address,
                    birthDate
            );

            ra.addFlashAttribute(
                    "success",
                    "Cập nhật thông tin cá nhân thành công"
            );

        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/profile";
    }

    // ---------- Đổi mật khẩu ----------
    @PostMapping("/profile/password")
    public String changePassword(
            Principal principal,
            @RequestParam String oldPassword,
            @RequestParam String newPassword,
            @RequestParam String confirm,
            RedirectAttributes ra) {

        try {
            accountService.changePassword(
                    principal.getName(),
                    oldPassword,
                    newPassword,
                    confirm
            );

            ra.addFlashAttribute(
                    "success",
                    "Đổi mật khẩu thành công"
            );

        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }

        return "redirect:/profile";
    }

    // ---------- Trang chủ / Tổng quan ----------
    @GetMapping("/")
    public String home(Model model) {

        model.addAttribute("view", "home");

        // Tổng số sách
        model.addAttribute(
                "totalBooks",
                dashboardService.getTotalBooks()
        );

        // Tổng số độc giả
        model.addAttribute(
                "totalReaders",
                dashboardService.getTotalReaders()
        );

        // Tổng số phiếu mượn
        model.addAttribute(
                "totalBorrows",
                dashboardService.getTotalBorrows()
        );

        // Số phiếu đã trả
        model.addAttribute(
                "returned",
                dashboardService.getReturned()
        );

        // Số phiếu đang mượn
        model.addAttribute(
                "borrowing",
                dashboardService.getBorrowing()
        );

        // Số phiếu quá hạn
        model.addAttribute(
                "overdue",
                dashboardService.getOverdue()
        );

        // Số bản sao sách có sẵn
        model.addAttribute(
                "copiesAvailable",
                dashboardService.getCopiesAvailable()
        );

        // Số bản sao sách đang được mượn
        model.addAttribute(
                "copiesBorrowed",
                dashboardService.getCopiesBorrowed()
        );

        return "index";
    }

    // ---------- Quản lý sách ----------
    @GetMapping("/books")
    public String books(Model model) {
        return soon(model, "books", "Quản lý sách");
    }

    private String soon(
            Model model,
            String view,
            String title) {

        model.addAttribute("view", view);
        model.addAttribute("title", title);

        return "index";
    }
}