package com.semiheren.lorecaravan.web;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Serves the home page and a small HTMX demo fragment. */
@Controller
public class HomeController {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @GetMapping("/hx/ping")
    public String ping(Model model) {
        model.addAttribute("serverTime", LocalTime.now().format(TIME_FORMAT));
        return "fragments/ping :: ping";
    }
}
