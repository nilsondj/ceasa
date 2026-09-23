package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.parametros.domain.PrazoRemessaFilial;
import br.com.fastshop.gan.parametros.repository.PrazoRemessaFilialRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Prazo de antecedência (em dias) para emissão/impressão de remessa, por filial e por dia da
 * semana da data de entrega — equivalente a {@code busca_prazo_remessa(cFilialOrig, dDtEntrega)}
 * (`ganlib4.prg:27446-27488`). Ver
 * docs-claude/business-rules/08d-natureza-operacao-calendario.md, seção "Uso real: prazo de
 * emissão de remessa por dia da semana da entrega".
 */
@Service
public class PrazoRemessaService {

    /** {@code "padrao do sistema para emissao de remessa"} (`ganlib4.prg:27451,27485-27486`) —
     *  usado quando a filial não tem registro cadastrado. */
    private static final int PRAZO_PADRAO_DIAS = 5;

    private final PrazoRemessaFilialRepository repository;

    public PrazoRemessaService(PrazoRemessaFilialRepository repository) {
        this.repository = repository;
    }

    public int buscarPrazo(String filial, LocalDate dataEntrega) {
        return repository.findById(filial)
                .map(prazo -> prazoDoDia(prazo, dataEntrega.getDayOfWeek()))
                .orElse(PRAZO_PADRAO_DIAS);
    }

    private int prazoDoDia(PrazoRemessaFilial prazo, DayOfWeek diaSemana) {
        return switch (diaSemana) {
            case SUNDAY -> prazo.getDomingo();
            case MONDAY -> prazo.getSegunda();
            case TUESDAY -> prazo.getTerca();
            case WEDNESDAY -> prazo.getQuarta();
            case THURSDAY -> prazo.getQuinta();
            case FRIDAY -> prazo.getSexta();
            case SATURDAY -> prazo.getSabado();
        };
    }
}
