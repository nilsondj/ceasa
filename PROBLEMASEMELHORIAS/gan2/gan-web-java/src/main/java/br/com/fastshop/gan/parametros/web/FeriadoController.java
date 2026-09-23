package br.com.fastshop.gan.parametros.web;

import br.com.fastshop.gan.parametros.domain.Feriado;
import br.com.fastshop.gan.parametros.domain.FeriadoRegional;
import br.com.fastshop.gan.parametros.repository.FeriadoRegionalRepository;
import br.com.fastshop.gan.parametros.repository.FeriadoRepository;
import br.com.fastshop.gan.parametros.service.FeriadoService;
import br.com.fastshop.gan.parametros.web.dto.FeriadoRegionalRequest;
import br.com.fastshop.gan.parametros.web.dto.FeriadoRequest;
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

/** Feriados e dia útil — equivalente a {@code feriado()}/{@code eh_feriado()}/{@code retorna_dia_util()}. */
@RestController
@RequestMapping("/api/parametros/fiscal")
public class FeriadoController {

    private final FeriadoRepository feriadoRepository;
    private final FeriadoRegionalRepository feriadoRegionalRepository;
    private final FeriadoService feriadoService;

    public FeriadoController(FeriadoRepository feriadoRepository, FeriadoRegionalRepository feriadoRegionalRepository,
                              FeriadoService feriadoService) {
        this.feriadoRepository = feriadoRepository;
        this.feriadoRegionalRepository = feriadoRegionalRepository;
        this.feriadoService = feriadoService;
    }

    @GetMapping("/feriados/verificar")
    public boolean feriado(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return feriadoService.feriado(data);
    }

    @GetMapping("/feriados-regionais/verificar")
    public boolean ehFeriado(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                              @RequestParam(required = false) String uf,
                              @RequestParam(required = false) Integer cidadeCodigo) {
        return feriadoService.ehFeriado(data, uf, cidadeCodigo);
    }

    @GetMapping("/dia-util")
    public LocalDate diaUtil(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                              @RequestParam(defaultValue = "false") boolean retrocede,
                              @RequestParam(required = false) String uf,
                              @RequestParam(required = false) Integer cidadeCodigo) {
        return feriadoService.retornaDiaUtil(data, retrocede, uf, cidadeCodigo);
    }

    @PostMapping("/feriados")
    @ResponseStatus(HttpStatus.CREATED)
    public Feriado cadastrarFeriado(@Valid @RequestBody FeriadoRequest request) {
        return feriadoRepository.save(new Feriado(request.data(), request.descricao()));
    }

    @PostMapping("/feriados-regionais")
    @ResponseStatus(HttpStatus.CREATED)
    public FeriadoRegional cadastrarFeriadoRegional(@Valid @RequestBody FeriadoRegionalRequest request) {
        FeriadoRegional feriado = new FeriadoRegional();
        feriado.setUf(request.uf());
        feriado.setCidadeCodigo(request.cidadeCodigo());
        feriado.setMes(request.mes());
        feriado.setDia(request.dia());
        feriado.setAno(request.ano());
        feriado.setDescricao(request.descricao());
        return feriadoRegionalRepository.save(feriado);
    }
}
