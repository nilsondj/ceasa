package br.com.fastshop.gan.parametros.celular.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.celular.repository.OperadoraCelularRepository;
import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPlano;
import br.com.fastshop.gan.parametros.celular.domain.ModalidadePlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.TipoPlanoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PlanoCelularRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importa o arquivo de cadastro de planos de celular ({@code cad_plano_celular_*.txt}) — equivalente
 * a {@code Imp_Planos()} (`imp_celular.prg:108-337`). Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Opção 1 — Imp_Planos()".
 *
 * <p><b>Replicação literal</b>: validação "tudo ou nada" por arquivo — se qualquer linha tiver
 * erro, nenhuma linha é gravada.
 */
@Service
public class ImportacaoPlanoCelularService {

    private static final ModalidadePlanoCelular[] MODALIDADES = ModalidadePlanoCelular.values();

    private final ValidacaoImportacaoPlanoService validacaoImportacaoPlanoService;
    private final OperadoraCelularRepository operadoraCelularRepository;
    private final PlanoCelularRepository planoCelularRepository;
    private final DesativarPlanoService desativarPlanoService;

    public ImportacaoPlanoCelularService(ValidacaoImportacaoPlanoService validacaoImportacaoPlanoService,
                                          OperadoraCelularRepository operadoraCelularRepository,
                                          PlanoCelularRepository planoCelularRepository,
                                          DesativarPlanoService desativarPlanoService) {
        this.validacaoImportacaoPlanoService = validacaoImportacaoPlanoService;
        this.operadoraCelularRepository = operadoraCelularRepository;
        this.planoCelularRepository = planoCelularRepository;
        this.desativarPlanoService = desativarPlanoService;
    }

    @Transactional
    public void importarArquivo(List<LinhaImportacaoPlano> linhas) {
        List<String> erros = new ArrayList<>();
        for (LinhaImportacaoPlano linha : linhas) {
            boolean operadoraCadastrada = linha.operadora() != null && operadoraCelularRepository
                    .findById(linha.operadora()).isPresent();
            erros.addAll(validacaoImportacaoPlanoService.validarLinha(linha, operadoraCadastrada));
        }
        if (!erros.isEmpty()) {
            throw new RegraNegocioException("Erro na validacao dos dados: " + String.join("; ", erros));
        }

        for (LinhaImportacaoPlano linha : linhas) {
            gravarLinha(linha);
        }
    }

    private void gravarLinha(LinhaImportacaoPlano linha) {
        PlanoCelular.Chave chave = new PlanoCelular.Chave(linha.operadora(), linha.codigoPlano());
        PlanoCelular plano = planoCelularRepository.findById(chave)
                .orElseGet(() -> new PlanoCelular(linha.operadora(), linha.codigoPlano()));
        plano.setAtivo("S".equals(linha.planoAtivo()));
        plano.setTipoPlano("R".equals(linha.tipoPlano()) ? TipoPlanoCelular.PRE_PAGO : TipoPlanoCelular.POS_PAGO);
        plano.setTecel("S".equals(linha.tecel()));
        plano.setModalidade(MODALIDADES[Integer.parseInt(linha.modalidade()) - 1]);
        plano.setValorPlano(linha.valorPlano());
        planoCelularRepository.save(plano);

        if (!plano.isAtivo()) {
            desativarPlanoService.desativar(linha.operadora(), linha.codigoPlano());
        }
    }
}
