package br.com.fastshop.gan.parametros.web;

import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import br.com.fastshop.gan.parametros.repository.ParametroFilialRepository;
import br.com.fastshop.gan.parametros.web.dto.ParametroFilialRequest;
import br.com.fastshop.gan.parametros.web.dto.ParametroFilialResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Cadastro mínimo de parâmetros da filial (SPARAMTO) — só os campos usados pelo gerador de IDs. */
@RestController
@RequestMapping("/api/parametros/filiais")
public class ParametroFilialController {

    private final ParametroFilialRepository repository;

    public ParametroFilialController(ParametroFilialRepository repository) {
        this.repository = repository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ParametroFilialResponse criar(@Valid @RequestBody ParametroFilialRequest request) {
        ParametroFilial parametro = new ParametroFilial();
        parametro.setEmpresa(request.empresa());
        parametro.setFilial(request.filial());
        parametro.setPserie(request.pserie());
        parametro.setPserienfe(request.pserienfe());
        return ParametroFilialResponse.de(repository.save(parametro));
    }
}
