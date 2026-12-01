package ma.mobility.gateway;

import ma.mobility.canonical.Mode;
import ma.mobility.canonical.Offer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/v1")
public class SearchController {

    public record SearchResult(List<Offer> offers, List<Mode> unavailable) { }

    private static final Logger log = LoggerFactory.getLogger(SearchController.class);
    private static final List<Mode> MODES = List.of(Mode.RAIL, Mode.AIR, Mode.CAR);

    private final OperatorClient operators;
    private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();

    public SearchController(OperatorClient operators) {
        this.operators = operators;
    }

    @GetMapping("/search")
    public SearchResult search(@RequestParam String origin,
                               @RequestParam String destination,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        Map<Mode, CompletableFuture<List<Offer>>> calls = new EnumMap<>(Mode.class);
        for (Mode mode : MODES) {
            calls.put(mode, CompletableFuture.supplyAsync(
                    () -> operators.search(mode, origin, destination, date.toString()), pool));
        }

        List<Offer> offers = new ArrayList<>();
        List<Mode> unavailable = new ArrayList<>();
        calls.forEach((mode, call) -> {
            try {
                offers.addAll(call.join());
            } catch (CompletionException e) {
                log.warn("Opérateur {} indisponible pour cette recherche : {}", mode, e.getCause().toString());
                unavailable.add(mode);
            }
        });
        offers.sort(Comparator.comparing(Offer::departure));
        return new SearchResult(offers, unavailable);
    }
}