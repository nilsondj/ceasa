package br.com.fastshop.gan.rh.ponto.service;

import br.com.fastshop.gan.rh.ponto.domain.CargoTac;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Decide se um funcionário está sujeito ao controle de ponto numa data — equivalente a
 * {@code TAC_Funcionario_Sujeito} (`ganlib3.prg:53707-53823`). Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.5.
 *
 * <p><b>Replicação literal de precedência</b>: sem nenhuma exceção em {@code RHLIBTAC}, o
 * funcionário **não** está sujeito ao TAC por padrão (a tabela funciona como opt-in via filial, não
 * opt-out) — comportamento confirmado, replicado tal qual. A exceção por funcionário sobrescreve a
 * de filial usando o **último** registro vigente encontrado na varredura (sem corte no primeiro
 * match), e o cargo tem a palavra final: só é aplicado quando as exceções de filial/funcionário já
 * tiverem marcado o funcionário como sujeito.
 */
@Service
public class SujeitoTacService {

    public boolean determinar(String filial, LocalDate data, List<LiberacaoTac> excecoesFilial,
                               List<LiberacaoTac> excecoesFuncionario, CargoTac cargo) {
        boolean sujeito = false;
        for (LiberacaoTac excecao : excecoesFilial) {
            if (excecao.getTipo() == TipoLiberacaoTac.TAC && excecao.vigenteEm(data)) {
                sujeito = Boolean.TRUE.equals(excecao.getLiberaTac());
            }
        }
        for (LiberacaoTac excecao : excecoesFuncionario) {
            if (excecao.getTipo() == TipoLiberacaoTac.TAC && excecao.vigenteEm(data)) {
                sujeito = Boolean.TRUE.equals(excecao.getLiberaTac());
            }
        }
        if (!sujeito) {
            return false;
        }
        return cargo != null && cargo.isSujeitoTac();
    }
}
