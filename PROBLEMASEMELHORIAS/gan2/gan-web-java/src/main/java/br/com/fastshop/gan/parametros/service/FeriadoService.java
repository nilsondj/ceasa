package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.parametros.domain.FeriadoRegional;
import br.com.fastshop.gan.parametros.repository.FeriadoRegionalRepository;
import br.com.fastshop.gan.parametros.repository.FeriadoRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Verificação de feriado e cálculo de dia útil — cobre as **duas** funções de feriado que
 * coexistem no legado, sem relação entre si. Ver
 * docs-claude/business-rules/08d-natureza-operacao-calendario.md, seção "Feriados e Dia Útil".
 */
@Service
public class FeriadoService {

    /** {@code ganlib1.prg:13505} — lista fixa hardcoded (formato DD/MM), preservada idêntica ao
     *  legado. Não inclui feriados móveis (Carnaval, Sexta-Feira Santa, Corpus Christi). */
    private static final Set<MonthDay> FERIADOS_NACIONAIS_FIXOS = Set.of(
            MonthDay.of(1, 1), MonthDay.of(4, 21), MonthDay.of(5, 1), MonthDay.of(9, 7),
            MonthDay.of(10, 12), MonthDay.of(11, 2), MonthDay.of(11, 15), MonthDay.of(12, 25));

    private final FeriadoRepository feriadoRepository;
    private final FeriadoRegionalRepository feriadoRegionalRepository;

    public FeriadoService(FeriadoRepository feriadoRepository, FeriadoRegionalRepository feriadoRegionalRepository) {
        this.feriadoRepository = feriadoRepository;
        this.feriadoRegionalRepository = feriadoRegionalRepository;
    }

    /**
     * Equivalente a {@code feriado(mpdt1)} (`ganlib1.prg:13480-13505`) — a função de feriado mais
     * usada no sistema (cálculo de vencimento/depósito/PDV). Consulta {@code TFERIADO} **e**,
     * sempre, a lista fixa de 8 feriados nacionais hardcoded — não consulta {@code ECALEND}.
     */
    public boolean feriado(LocalDate data) {
        if (feriadoRepository.findByData(data).isPresent()) {
            return true;
        }
        return FERIADOS_NACIONAIS_FIXOS.contains(MonthDay.from(data));
    }

    /**
     * Equivalente a {@code eh_feriado(p_data, pUF, pCidade)} (`ganlib2.prg:29414-29473`) —
     * consulta {@code ECALEND} com granularidade nacional/estadual/municipal, cada nível testado
     * primeiro como recorrente (mesmo mês/dia, todo ano) e depois como data específica.
     * <b>Não</b> consulta {@code TFERIADO} nem a lista fixa de {@link #feriado(LocalDate)} — são
     * mecanismos independentes no legado, preservados independentes aqui.
     *
     * @param uf      {@code null} restringe a checagem ao nível nacional
     * @param cidadeCodigo só é considerado quando {@code uf} também é informado (nível municipal)
     */
    public boolean ehFeriado(LocalDate data, String uf, Integer cidadeCodigo) {
        List<FeriadoRegional> candidatos =
                feriadoRegionalRepository.findByMesAndDia(data.getMonthValue(), data.getDayOfMonth());

        for (FeriadoRegional f : candidatos) {
            if (f.getAno() != null && f.getAno() != data.getYear()) {
                continue;
            }
            boolean nacional = f.getUf() == null && f.getCidadeCodigo() == null;
            boolean estadual = uf != null && uf.equals(f.getUf()) && f.getCidadeCodigo() == null;
            boolean municipal = uf != null && cidadeCodigo != null
                    && uf.equals(f.getUf()) && cidadeCodigo.equals(f.getCidadeCodigo());
            if (nacional || estadual || municipal) {
                return true;
            }
        }
        return false;
    }

    /**
     * Equivalente a {@code retorna_dia_util(dt, pRetrocede, pUF, pCidade)}
     * (`ganlib2.prg:29415-29430`) — avança (ou retrocede, se {@code retrocede=true}) dia a dia até
     * encontrar uma data que não seja sábado, domingo nem feriado (via {@link #ehFeriado}).
     */
    public LocalDate retornaDiaUtil(LocalDate data, boolean retrocede, String uf, Integer cidadeCodigo) {
        LocalDate atual = data;
        while (atual.getDayOfWeek() == DayOfWeek.SATURDAY || atual.getDayOfWeek() == DayOfWeek.SUNDAY
                || ehFeriado(atual, uf, cidadeCodigo)) {
            atual = retrocede ? atual.minusDays(1) : atual.plusDays(1);
        }
        return atual;
    }
}
