package br.com.fastshop.gan.rh.ponto.service;

import br.com.fastshop.gan.rh.ponto.domain.Afastamento;
import br.com.fastshop.gan.rh.ponto.domain.CargoTac;
import br.com.fastshop.gan.rh.ponto.domain.ConfiguracaoTac;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import br.com.fastshop.gan.rh.ponto.domain.ResultadoAcessoTac;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Gate de acesso ao sistema — equivalente a {@code TAC_Sistema_Liberado}
 * (`ganlib3.prg:53872-54016`), chamado a cada login/transação relevante no legado. Compõe, nesta
 * ordem: (1) se o funcionário não está sujeito ao TAC, libera incondicionalmente; (2) se está
 * afastado, bloqueia com prioridade sobre a checagem de ponto; (3) senão, valida a consistência das
 * marcações do dia. Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.6.
 */
@Service
public class AcessoTacService {

    private final SujeitoTacService sujeitoTacService;
    private final ConsistenciaPontoService consistenciaPontoService;

    public AcessoTacService(SujeitoTacService sujeitoTacService, ConsistenciaPontoService consistenciaPontoService) {
        this.sujeitoTacService = sujeitoTacService;
        this.consistenciaPontoService = consistenciaPontoService;
    }

    public ResultadoAcessoTac verificarAcesso(String filial, LocalDate data, int minutoAtualDoDia,
                                               List<LiberacaoTac> excecoesFilial, List<LiberacaoTac> excecoesFuncionario,
                                               CargoTac cargo, List<Afastamento> afastamentos,
                                               List<Marcacao> marcacoesDoDia, ConfiguracaoTac parametros,
                                               List<LiberacaoTac> liberacoesHex) {
        boolean sujeito = sujeitoTacService.determinar(filial, data, excecoesFilial, excecoesFuncionario, cargo);
        if (!sujeito) {
            return ResultadoAcessoTac.criarLiberado();
        }
        boolean afastado = afastamentos.stream().anyMatch(a -> a.vigenteEm(data));
        if (afastado) {
            return ResultadoAcessoTac.criarBloqueado("Sistema nao disponivel! Funcionario afastado no periodo.");
        }
        return ResultadoAcessoTac.deConsistencia(
                consistenciaPontoService.verificar(marcacoesDoDia, parametros, liberacoesHex, minutoAtualDoDia));
    }
}
