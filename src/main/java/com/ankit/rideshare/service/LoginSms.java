package com.ankit.rideshare.service;

import com.ankit.rideshare.exception.InvalidRequestException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public class LoginSms {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper mapper;

    public LoginSms(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    static String destination(String phone) {
        String number = phone.replaceAll("[ ()-]", "");
        if (number.matches("[6-9][0-9]{9}")) return "+91" + number;
        if (number.matches("[+][1-9][0-9]{7,14}")) return number;
        throw new InvalidRequestException("Use an Indian mobile number or include your country code");
    }

    // The literal free key cannot draw on a paid SMS balance.
    public void send(String destination, String otp) {
        String message = "Your RideShare login code is " + otp + ". Valid for 5 minutes. Never share this login code.";
        String form = "key=textbelt&phone=" + URLEncoder.encode(destination, UTF_8)
                + "&message=" + URLEncoder.encode(message, UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://textbelt.com/text"))
                .timeout(Duration.ofSeconds(7))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200 && mapper.readTree(response.body()).path("success").asBoolean(false)) {
                return;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | tools.jackson.core.JacksonException ignored) {
            // Do not log a provider response or the message.
        }
        throw new Unavailable();
    }

    public static class Unavailable extends RuntimeException {}
}
