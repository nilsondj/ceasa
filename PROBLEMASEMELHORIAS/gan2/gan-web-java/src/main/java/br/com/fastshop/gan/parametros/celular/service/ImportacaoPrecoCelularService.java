package br.com.fastshop.gan.parametros.celular.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.celular.repository.OperadoraCelularRepository;
import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPreco;
import br.com.fastshop.gan.parametros.celular.domain.ModalidadePlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PrecoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PlanoCelularRepository;
import br.com.fastshop.gan.parametros.celular.repository.PrecoCelularRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importa o arquivo de preços de celular ({@code precos_celular_*.txt}) — equivalente a
 * {@code Imp_PrecoCelPlanos()} (`imp_celular.prg:456-741`). Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Opção 2 —
 * Imp_PrecoCelPlanos()".
 *
 * <p><b>Replicação literal</b>: validação "tudo ou nada" por arquivo, e {@code CDTCAD} é
 * sobrescrita com a data corrente em todo update, mesmo comportamento do legado (ver Javadoc de
 * {@link PrecoCelular}).
 */
@Service
public class ImportacaoPrecoCelularService {

    private static final ModalidadePlanoCelular[] MODALIDADES = ModalidadePlanoCelular.values();

    private final ValidacaoImportacaoPrecoService validacaoImportacaoPrecoService;
    private final OperadoraCelularRepository operadoraCelularRepository;
    private final PlanoCelularRepository planoCelularRepository;
    private final PrecoCelularRepository precoCelularRepository;
    private final GeradorCodigoPlanoTecnicoService geradorCodigoPlanoTecnicoService;

    public ImportacaoPrecoCelularService(ValidacaoImportacaoPrecoService validacaoImportacaoPrecoService,
                                          OperadoraCelularRepository operadoraCelularRepository,
                                          PlanoCelularRepository planoCelularRepository,
                                          PrecoCelularRepository precoCelularRepository,
                                          GeradorCodigoPlanoTecnicoService geradorCodigoPlanoTecnicoService) {
        this.validacaoImportacaoPrecoService = validacaoImportacaoPrecoService;
        this.operadoraCelularRepository = operadoraCelularRepository;
        this.planoCelularRepository = planoCelularRepository;
        this.precoCelularRepository = precoCelularRepository;
        this.geradorCodigoPlanoTecnicoService = geradorCodigoPlanoTecnicoService;
    }

    @Transactional
    public void importarArquivo(List<LinhaImportacaoPreco> linhas, VerificadorReferenciasExternasPreco verificador) {
        List<String> erros = new ArrayList<>();
        for (LinhaImportacaoPreco linha : linhas) {
            boolean operadoraCadastrada = linha.operadora() != null
                    && operadoraCelularRepository.findById(linha.operadora()).isPresent();
            boolean planoCadastrado = linha.operadora() != null && linha.codigoPlano() != null
                    && planoCelularRepository.findById(new PlanoCelular.Chave(linha.operadora(), linha.codigoPlano()))
                            .isPresent();
            erros.addAll(validacaoImportacaoPrecoService.validarLinha(linha,
                    linha.tabelaVenda() != null && verificador.tabelaVendaExiste(linha.tabelaVenda()),
                    linha.codigoProduto() != null && verificador.produtoExiste(linha.codigoProduto()),
                    operadoraCadastrada, planoCadastrado,
                    linha.condicaoPagamento() != null && verificador.condicaoPagamentoExiste(linha.condicaoPagamento())));
        }
        if (!erros.isEmpty()) {
            throw new RegraNegocioException("Erro na validacao dos dados: " + String.join("; ", erros));
        }

        for (LinhaImportacaoPreco linha : linhas) {
            gravarLinha(linha);
        }
    }

    private void gravarLinha(LinhaImportacaoPreco linha) {
        PrecoCelular.Chave chave = new PrecoCelular.Chave(
                linha.tabelaVenda(), linha.codigoProduto(), linha.operadora(), linha.codigoPlano());
        PrecoCelular preco = precoCelularRepository.findById(chave).orElse(null);
        boolean novo = preco == null;
        if (novo) {
            preco = new PrecoCelular(linha.tabelaVenda(), linha.codigoProduto(), linha.operadora(), linha.codigoPlano());
            preco.setCodigoPlanoTecnico(geradorCodigoPlanoTecnicoService.gerar());
        }
        preco.setPreco(linha.preco());
        preco.setDataInicio(linha.dataInicio());
        preco.setDataFim(linha.dataFim());
        preco.setRebateFinanceiro(linha.valorRebate());
        preco.setAtivo("S".equals(linha.ativo()));
        preco.setCondicaoPagamento(linha.condicaoPagamento());
        preco.setModalidade(MODALIDADES[Integer.parseInt(linha.modalidade()) - 1]);
        preco.setUsuario("PRICEZ");
        preco.setDataCadastro(LocalDate.now());
        precoCelularRepository.save(preco);
    }
}
