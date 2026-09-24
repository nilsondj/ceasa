package br.com.fastshop.gan.rh.ponto.service;

import br.com.fastshop.gan.rh.ponto.domain.ConfiguracaoTac;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import br.com.fastshop.gan.rh.ponto.domain.ResultadoConsistenciaPonto;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Valida as marcações do dia e o limite de jornada — equivalente a {@code TAC_PontoOK}
 * (`ganlib3.prg:54086-54294`). Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.7.
 *
 * <p><b>Replicação literal não corrigida (ponto de validação humana #3 da Fase 2)</b>: o legado
 * testa {@code mod(len(aMarcacao),2)=0} para decidir o bloqueio por "marcação de entrada/retorno
 * não localizada" — o comentário e a mensagem de tela sugerem que a intenção é bloquear quando a
 * contagem é **ímpar**, mas a expressão como está bloqueia quando é **par**. A própria Fase 2 não
 * conseguiu confirmar qual dos dois é o comportamento correto sem um ambiente de teste real. Esta
 * reescrita replica a expressão tal como está no código (bloqueia contagem par), não a intenção
 * descrita no comentário — corrigir sem confirmação fabricaria um comportamento não validado.
 */
@Service
public class ConsistenciaPontoService {

    public ResultadoConsistenciaPonto verificar(List<Marcacao> marcacoesDoDia, ConfiguracaoTac parametros,
                                                 List<LiberacaoTac> liberacoesHex, int minutoAtualDoDia) {
        if (parametros == null) {
            return ResultadoConsistenciaPonto.ok();
        }
        int quantidade = marcacoesDoDia.size();
        if (quantidade == 0) {
            return ResultadoConsistenciaPonto.ok();
        }
        if (quantidade % 2 == 0) {
            return ResultadoConsistenciaPonto.bloqueado("Marcacao de entrada/retorno nao localizada");
        }
        if (quantidade == 3 && parametros.isAlmocoObrigatorio()) {
            int intervaloAlmoco = marcacoesDoDia.get(2).getHora() - marcacoesDoDia.get(1).getHora();
            Integer minimo = parametros.getMinAlmocoMinutos();
            if (minimo != null && intervaloAlmoco < minimo) {
                return ResultadoConsistenciaPonto.bloqueado(
                        "Intervalo de almoco inferior ao minimo permitido (" + minimo + " min)");
            }
        }
        int jornadaMinutos = calcularJornadaMinutos(marcacoesDoDia, minutoAtualDoDia);
        if (jornadaMinutos <= parametros.getMaxHorasDiaMinutos()) {
            return ResultadoConsistenciaPonto.ok();
        }
        int excedenteMinutos = jornadaMinutos - parametros.getMaxHorasDiaMinutos();
        if (excedenteMinutos > parametros.getMaxHoraExtraDiaMinutos()) {
            return ResultadoConsistenciaPonto.bloqueado(
                    "Jornada de trabalho excede o limite diario e o limite de hora extra permitido");
        }
        boolean dentroJanelaAutoliberacao =
                excedenteMinutos * 60 <= parametros.getIntervaloAutoliberacaoSegundos();
        boolean temLiberacaoHexVigente = liberacoesHex.stream()
                .anyMatch(l -> l.getTipo() == TipoLiberacaoTac.HEX && l.cobreHorario(minutoAtualDoDia));
        if (temLiberacaoHexVigente) {
            return ResultadoConsistenciaPonto.ok();
        }
        if (dentroJanelaAutoliberacao) {
            return ResultadoConsistenciaPonto.requerAutoliberacao(
                    "Jornada de trabalho excede o limite diario. Deseja liberar o excedente?", excedenteMinutos);
        }
        return ResultadoConsistenciaPonto.bloqueado(
                "Jornada de trabalho excede o limite diario. Solicite ao gerente a liberacao.");
    }

    private int calcularJornadaMinutos(List<Marcacao> marcacoesDoDia, int minutoAtualDoDia) {
        int total = 0;
        int i = 0;
        for (; i + 1 < marcacoesDoDia.size(); i += 2) {
            total += marcacoesDoDia.get(i + 1).getHora() - marcacoesDoDia.get(i).getHora();
        }
        if (i < marcacoesDoDia.size()) {
            total += minutoAtualDoDia - marcacoesDoDia.get(i).getHora();
        }
        return total;
    }
}
