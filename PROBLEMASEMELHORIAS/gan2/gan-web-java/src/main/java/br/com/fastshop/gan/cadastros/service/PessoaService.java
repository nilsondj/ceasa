package br.com.fastshop.gan.cadastros.service;

import br.com.fastshop.gan.cadastros.domain.CepEndereco;
import br.com.fastshop.gan.cadastros.domain.Pessoa;
import br.com.fastshop.gan.cadastros.domain.StatusCadastro;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.cadastros.repository.PessoaRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de cliente/fornecedor/transportadora — equivalente a
 * {@code CadastraClienteSitexGAN} (várias origens: API, MarketPlace, RM, SAP).
 * Ver docs-claude/business-rules/01a-cliente-fornecedor-credito.md.
 */
@Service
public class PessoaService {

    private final PessoaRepository pessoaRepository;
    private final CepService cepService;
    private final CreditoService creditoService;

    public PessoaService(PessoaRepository pessoaRepository, CepService cepService, CreditoService creditoService) {
        this.pessoaRepository = pessoaRepository;
        this.cepService = cepService;
        this.creditoService = creditoService;
    }

    /**
     * Cadastra uma nova pessoa. Regras replicadas do legado:
     * <ul>
     *   <li>CPF/CNPJ não pode se repetir (o legado não impunha unicidade estrita de forma
     *       consistente em todos os fluxos — aqui isso é deliberadamente reforçado).</li>
     *   <li>Endereço é completado automaticamente a partir do CEP quando logradouro/bairro não
     *       são informados (equivalente a {@code BuscaCEP} preenchendo a tela de cadastro).</li>
     *   <li>Data de cadastro é sempre a data corrente (não vem do cliente).</li>
     * </ul>
     */
    @Transactional
    public Pessoa cadastrar(Pessoa pessoa, String usuarioResponsavel) {
        if (pessoaRepository.existsByCpfCnpj(pessoa.getCpfCnpj())) {
            throw new RegraNegocioException("Já existe cadastro para o CPF/CNPJ informado: " + pessoa.getCpfCnpj());
        }

        if (pessoa.getCep() != null && !pessoa.getCep().isBlank()
                && (pessoa.getLogradouro() == null || pessoa.getLogradouro().isBlank())) {
            preencherEnderecoPorCep(pessoa);
        }

        pessoa.setDataCadastro(LocalDate.now());
        pessoa.setUsuarioCadastro(usuarioResponsavel);
        pessoa.setStatusCadastro(StatusCadastro.ATIVO);

        return pessoaRepository.save(pessoa);
    }

    /** Preenche logradouro/bairro/cidade a partir do CEP — equivalente ao preenchimento
     *  automático de {@code TelaCEP} em {@code ganlib6.prg}. */
    private void preencherEnderecoPorCep(Pessoa pessoa) {
        CepEndereco endereco = cepService.buscar(pessoa.getCep());
        pessoa.setLogradouro(endereco.getLogradouro());
        pessoa.setBairro(endereco.getBairro());
        pessoa.setCidade(endereco.getCidade());
    }

    public Pessoa buscarPorCodigo(String codigo) {
        return pessoaRepository.findById(codigo)
                .orElseThrow(() -> new RegraNegocioException("Pessoa não encontrada: " + codigo));
    }

    /**
     * Bloqueio/desbloqueio manual persistidos numa única transação — {@link #buscarPorCodigo} não
     * é {@code @Transactional} (a entidade retornada já vem desanexada, já que
     * {@code spring.jpa.open-in-view=false}), então mutar {@link Pessoa} fora de uma transação que
     * também a grava nunca chega ao banco (a resposta da API parecia certa, mas nada era
     * persistido — bug encontrado por {@code PessoaControllerIT}, que relê via repositório depois
     * da chamada). {@link CreditoService#bloquearManualmente}/{@code #desbloquearManualmente} só
     * mutam o objeto em memória por design (ver Javadoc de {@link CreditoService}) — quem chama é
     * responsável por persistir, e agora é aqui, não mais no controller.
     */
    @Transactional
    public Pessoa bloquear(String codigo, String motivo, String usuarioResponsavel) {
        Pessoa pessoa = buscarPorCodigo(codigo);
        creditoService.bloquearManualmente(pessoa, motivo, usuarioResponsavel);
        return pessoaRepository.save(pessoa);
    }

    @Transactional
    public Pessoa desbloquear(String codigo, String usuarioResponsavel) {
        Pessoa pessoa = buscarPorCodigo(codigo);
        creditoService.desbloquearManualmente(pessoa, usuarioResponsavel);
        return pessoaRepository.save(pessoa);
    }
}
