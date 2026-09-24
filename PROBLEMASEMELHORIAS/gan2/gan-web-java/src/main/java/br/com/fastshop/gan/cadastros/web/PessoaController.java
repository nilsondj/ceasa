package br.com.fastshop.gan.cadastros.web;

import br.com.fastshop.gan.cadastros.domain.LogAlteracaoCliente;
import br.com.fastshop.gan.cadastros.domain.Pessoa;
import br.com.fastshop.gan.cadastros.repository.LogAlteracaoClienteRepository;
import br.com.fastshop.gan.cadastros.service.CreditoService;
import br.com.fastshop.gan.cadastros.service.PessoaService;
import br.com.fastshop.gan.cadastros.web.dto.BloqueioRequest;
import br.com.fastshop.gan.cadastros.web.dto.PessoaRequest;
import br.com.fastshop.gan.cadastros.web.dto.PessoaResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Substitui o CRUD de cliente/fornecedor exposto por {@code api-customer.prg} no legado.
 * Ver docs-claude/business-rules/01a-cliente-fornecedor-credito.md.
 */
@RestController
@RequestMapping("/api/pessoas")
public class PessoaController {

    private final PessoaService pessoaService;
    private final CreditoService creditoService;
    private final LogAlteracaoClienteRepository logAlteracaoClienteRepository;

    public PessoaController(PessoaService pessoaService, CreditoService creditoService,
                             LogAlteracaoClienteRepository logAlteracaoClienteRepository) {
        this.pessoaService = pessoaService;
        this.creditoService = creditoService;
        this.logAlteracaoClienteRepository = logAlteracaoClienteRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PessoaResponse cadastrar(@Valid @RequestBody PessoaRequest request, Authentication authentication) {
        Pessoa pessoa = new Pessoa();
        pessoa.setCodigo(request.codigo());
        pessoa.setNome(request.nome());
        pessoa.setNomeReduzido(request.nomeReduzido());
        pessoa.setCpfCnpj(request.cpfCnpj().replaceAll("\\D", ""));
        pessoa.setTipoPessoa(request.tipoPessoa());
        pessoa.setInscricaoEstadual(request.inscricaoEstadual());
        pessoa.setInscricaoMunicipal(request.inscricaoMunicipal());
        pessoa.setLogradouro(request.logradouro());
        pessoa.setNumero(request.numero());
        pessoa.setComplemento(request.complemento());
        pessoa.setBairro(request.bairro());
        pessoa.setCep(request.cep() != null ? request.cep().replaceAll("\\D", "") : null);
        pessoa.setTelefone(request.telefone());
        pessoa.setCelular(request.celular());
        pessoa.setEmail(request.email());

        Pessoa salva = pessoaService.cadastrar(pessoa, nomeUsuario(authentication));
        return PessoaResponse.de(salva);
    }

    @GetMapping("/{codigo}")
    public PessoaResponse buscar(@PathVariable String codigo) {
        return PessoaResponse.de(pessoaService.buscarPorCodigo(codigo));
    }

    @PostMapping("/{codigo}/bloquear")
    public PessoaResponse bloquear(@PathVariable String codigo, @Valid @RequestBody BloqueioRequest request,
                                    Authentication authentication) {
        Pessoa pessoa = pessoaService.buscarPorCodigo(codigo);
        creditoService.bloquearManualmente(pessoa, request.motivo(), nomeUsuario(authentication));
        return PessoaResponse.de(pessoa);
    }

    @PostMapping("/{codigo}/desbloquear")
    public PessoaResponse desbloquear(@PathVariable String codigo, Authentication authentication) {
        Pessoa pessoa = pessoaService.buscarPorCodigo(codigo);
        creditoService.desbloquearManualmente(pessoa, nomeUsuario(authentication));
        return PessoaResponse.de(pessoa);
    }

    /** Auditoria de alterações (LOG_CLI) — ver {@code LogAlteracaoClienteService}. */
    @GetMapping("/{codigo}/log-alteracoes")
    public List<LogAlteracaoCliente> logAlteracoes(@PathVariable String codigo) {
        return logAlteracaoClienteRepository.findByPessoaCodigoOrderByDataHoraDesc(codigo);
    }

    private String nomeUsuario(Authentication authentication) {
        return authentication != null ? authentication.getName() : "desconhecido";
    }
}
