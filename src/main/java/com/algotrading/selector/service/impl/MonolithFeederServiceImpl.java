package com.algotrading.selector.service.impl;

import com.algotrading.selector.config.MonolithProperties;
import com.algotrading.selector.dto.IntradaySymbolDTO;
import com.algotrading.selector.service.MonolithFeederService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class MonolithFeederServiceImpl implements MonolithFeederService {

    private final RestTemplate restTemplate;
    private final MonolithProperties monolithProps;

    @Override
    public boolean push(List<IntradaySymbolDTO> symbols) {
        if (symbols == null || symbols.isEmpty()) {
            log.warn("Push skipped: empty symbol list");
            return false;
        }

        String url = monolithProps.getBaseUrl()
                + "/api/symbols/replace?source=" + monolithProps.getPushSource();
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<List<IntradaySymbolDTO>> request = new HttpEntity<>(symbols, headers);

            ResponseEntity<Map> response = restTemplate.exchange(
                    url, HttpMethod.POST, request,
                    new ParameterizedTypeReference<Map>() {});

            boolean ok = response.getStatusCode().is2xxSuccessful();
            if (ok) {
                log.info("Pushed {} symbols to monolith ({})", symbols.size(), url);
            } else {
                log.warn("Monolith push returned {}", response.getStatusCode());
            }
            return ok;
        } catch (Exception e) {
            log.warn("Failed to push symbols to monolith at {}: {}", url, e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isMonolithReachable() {
        try {
            String url = monolithProps.getBaseUrl() + "/actuator/health";
            ResponseEntity<String> r = restTemplate.getForEntity(url, String.class);
            return r.getStatusCode().is2xxSuccessful();
        } catch (Exception e) {
            return false;
        }
    }
}
