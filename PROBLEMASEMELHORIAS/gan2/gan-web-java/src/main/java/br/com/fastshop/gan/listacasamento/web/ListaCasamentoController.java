package br.com.fastshop.gan.listacasamento.web;

import br.com.fastshop.gan.listacasamento.service.CriacaoListaCasamentoService;
import br.com.fastshop.gan.listacasamento.web.dto.ValidarCadastroListaRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cadastro de Lista de Casamento — equivalente a {@code CadNovaLst()}. */
@RestController
@RequestMapping("/api/lista-casamento")
public class ListaCasamentoController {

    private final CriacaoListaCasamentoService criacaoListaCasamentoService;

    public ListaCasamentoController(CriacaoListaCasamentoService criacaoListaCasamentoService) {
        this.criacaoListaCasamentoService = criacaoListaCasamentoService;
    }

    @PostMapping("/validar-cadastro")
    public LocalDate validarCadastro(@Valid @RequestBody ValidarCadastroListaRequest request) {
        criacaoListaCasamentoService.validarCadastro(request.cpfNoivo(), request.cpfNoiva(),
                request.cpfNoivoJaTemListaAberta(), request.cpfNoivaJaTemListaAberta(), request.dataCasamento(),
                request.diasLimite());
        return criacaoListaCasamentoService.calcularDataEncerramento(request.dataCasamento());
    }
}
