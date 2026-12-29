
package qltv.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.password.NoOpPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    /**
     * Mật khẩu được lưu và so sánh dạng chữ cái thường (không mã hóa) để trang quản lý
     * hiển thị được mật khẩu cụ thể. Chỉ phù hợp cho bản demo / đồ án.
     * Muốn quay lại mã hóa: đổi thành return new BCryptPasswordEncoder();
     */
    @Bean
    @SuppressWarnings("deprecation")
    public PasswordEncoder passwordEncoder() {
        return NoOpPasswordEncoder.getInstance();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf
                // Callback từ cổng thanh toán bên ngoài không có CSRF token; xác thực bằng HMAC
                .ignoringRequestMatchers("/api/payments/deposit/callback")
            )
            .authorizeHttpRequests(auth -> auth
                // Các trang không cần đăng nhập
                .requestMatchers(
                    "/login",
                    "/register",
                    "/forgot-password",
                    "/style.css"
                ).permitAll()

                // Callback thanh toán cọc: cổng thanh toán gọi vào, xác thực chữ ký trong controller
                .requestMatchers(HttpMethod.POST, "/api/payments/deposit/callback")
                    .permitAll()

                // Quản lý tài khoản: chỉ ADMIN
                .requestMatchers("/accounts/**")
                    .hasRole("ADMIN")

                // Quản lý độc giả và thống kê: ADMIN, LIBRARIAN
                .requestMatchers("/readers/**", "/statistics/**")
                    .hasAnyRole("ADMIN", "LIBRARIAN")

                // Xem và tìm kiếm sách: tất cả người dùng đã đăng nhập
                .requestMatchers(HttpMethod.GET, "/books", "/books/**")
                    .authenticated()

                // Thêm, sửa, xóa sách + bản sao: ADMIN và LIBRARIAN
                .requestMatchers(HttpMethod.POST, "/books/**")
                    .hasAnyRole("ADMIN", "LIBRARIAN")

                // Mượn - trả: ai đã đăng nhập cũng xem được (Độc giả chỉ thấy phiếu của mình,
                // BorrowController kiểm tra).
                .requestMatchers(HttpMethod.GET, "/borrows", "/borrows/**")
                    .authenticated()

                // Độc giả được tự thanh toán cọc / hủy phiếu chờ cọc / gửi yêu cầu mượn sách
                // (controller kiểm tra quyền sở hữu và vai trò); các POST còn lại chỉ ADMIN/LIBRARIAN.
                .requestMatchers(HttpMethod.POST,
                        "/borrows/*/pay", "/borrows/*/cancel", "/borrows/request")
                    .authenticated()
                .requestMatchers(HttpMethod.POST, "/borrows/**")
                    .hasAnyRole("ADMIN", "LIBRARIAN")

                // Các trang và chức năng còn lại cần đăng nhập
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .defaultSuccessUrl("/", true)
                .permitAll()
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
            );

        return http.build();
    }
}
