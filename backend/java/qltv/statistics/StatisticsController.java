
package qltv.statistics;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class StatisticsController {

    private final StatisticsService statisticsService;

    public StatisticsController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @GetMapping("/statistics")
    public String statistics(Model model) {

        model.addAttribute("view", "statistics");
        model.addAttribute("title", "Thống kê");

        model.addAttribute(
                "stats",
                statisticsService.getBorrowStats()
        );

        return "index";
    }
}
