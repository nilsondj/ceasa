package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.parametros.service.FeriadoService;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Prazo de cancelamento de NFS-e por município — equivalente a {@code fValDiasParaCancNFS(dEmissao,
 * codIBGE, codServico, lRetData)} (`lib_nfse.prg:1048-1085`). Ver
 * docs-claude/business-rules/02d-nfse-rps-complementares.md, seção "Prazo de cancelamento por
 * município".
 *
 * <p>Reaproveita {@link FeriadoService#retornaDiaUtil} (módulo Parâmetros, equivalente a
 * {@code retorna_dia_util()}) para o ajuste de fim de mês.
 *
 * <p><b>Replicação literal não corrigida</b>: quando o prazo calculado cruza para o mês seguinte,
 * o legado ajusta para o último dia útil do mês de emissão **na UF "SP", hardcoded,
 * independentemente do estado real do município** — a própria Fase 2 marca isso como "parece uma
 * regra pensada originalmente só para filiais paulistas, aplicada genericamente" (ponto de
 * validação humana #4). Replicado exatamente como está, sem generalizar por UF real do município.
 */
@Service
public class PrazoCancelamentoNfseService {

    private static final int PRAZO_ESPECIAL_FIM_DE_MES = 99;
    private static final String UF_HARDCODED_LEGADO = "SP";

    private final FeriadoService feriadoService;

    public PrazoCancelamentoNfseService(FeriadoService feriadoService) {
        this.feriadoService = feriadoService;
    }

    /**
     * @param diasCancelamento  {@code ALIQ_ISS.DIAS_CANC} — {@code 0} = nunca permitido,
     *                          {@code 99} = fim do mês de emissão, senão dias corridos
     * @return a data-limite de cancelamento, ou vazio quando {@code diasCancelamento == 0}
     *         (cancelamento não permitido para a combinação município+serviço)
     */
    public Optional<LocalDate> calcularDataLimite(LocalDate dataEmissao, int diasCancelamento) {
        if (diasCancelamento == 0) {
            return Optional.empty();
        }
        LocalDate fimDoMes = dataEmissao.with(TemporalAdjusters.lastDayOfMonth());
        if (diasCancelamento == PRAZO_ESPECIAL_FIM_DE_MES) {
            return Optional.of(fimDoMes);
        }
        LocalDate dataLimite = dataEmissao.plusDays(diasCancelamento);
        if (dataLimite.getMonth() != dataEmissao.getMonth() || dataLimite.getYear() != dataEmissao.getYear()) {
            dataLimite = feriadoService.retornaDiaUtil(fimDoMes, true, UF_HARDCODED_LEGADO, null);
        }
        return Optional.of(dataLimite);
    }

    public boolean prazoExpirado(LocalDate dataLimite, LocalDate hoje) {
        return hoje.isAfter(dataLimite);
    }
}
