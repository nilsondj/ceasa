package br.com.fastshop.gan.parametros.web;

import br.com.fastshop.gan.parametros.domain.PrazoRemessaFilial;
import br.com.fastshop.gan.parametros.repository.PrazoRemessaFilialRepository;
import br.com.fastshop.gan.parametros.service.PrazoRemessaService;
import br.com.fastshop.gan.parametros.web.dto.PrazoRemessaFilialRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Prazo de antecedência de emissão de remessa por filial/dia da semana — equivalente a {@code busca_prazo_remessa}. */
@RestController
@RequestMapping("/api/parametros/fiscal/prazo-remessa")
public class PrazoRemessaController {

    private final PrazoRemessaFilialRepository repository;
    private final PrazoRemessaService service;

    public PrazoRemessaController(PrazoRemessaFilialRepository repository, PrazoRemessaService service) {
        this.repository = repository;
        this.service = service;
    }

    @GetMapping
    public int buscar(@RequestParam String filial,
                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataEntrega) {
        return service.buscarPrazo(filial, dataEntrega);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PrazoRemessaFilial cadastrar(@Valid @RequestBody PrazoRemessaFilialRequest request) {
        PrazoRemessaFilial prazo = new PrazoRemessaFilial();
        prazo.setFilial(request.filial());
        prazo.setDomingo(request.domingo());
        prazo.setSegunda(request.segunda());
        prazo.setTerca(request.terca());
        prazo.setQuarta(request.quarta());
        prazo.setQuinta(request.quinta());
        prazo.setSexta(request.sexta());
        prazo.setSabado(request.sabado());
        return repository.save(prazo);
    }
}
