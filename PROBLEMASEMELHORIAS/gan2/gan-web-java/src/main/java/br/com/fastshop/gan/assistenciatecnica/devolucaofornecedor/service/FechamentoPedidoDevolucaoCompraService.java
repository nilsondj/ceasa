package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.service;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.VinculoFichaPedidoDevolucao;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.VinculoFichaPedidoDevolucaoRepository;
import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.FichaTecnicaRepository;
import br.com.fastshop.gan.assistenciatecnica.service.ArquivamentoFichaService;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conversão do pedido de devolução de compra em NF final e arquivamento da(s) ficha(s) técnica(s)
 * vinculadas — equivalente a {@code Detalhes_Pedido_devolucao_compras()} (`gan_2.prg:14958`). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 9.3.
 *
 * <p><b>Replicação literal não corrigida</b>: o texto de defeito ({@link FichaTecnica#getTextoDefeito()})
 * é truncado para 36 caracteres antes de receber o append do tipo/número da NF final
 * (`padr(...,36)`, `gan_2.prg:15446`) — a Fase 2 nota que isso pode cortar observações de triagem
 * mais longas sem aviso, mas não confirma se é um bug a corrigir; replicado como está.
 *
 * <p><b>Fora desta versão</b> (ver README): a alimentação da tabela de relatório {@code FDEVFOR} a
 * partir de {@code PDEVFOR} (relatório pré-calculado, já fora do escopo do próprio levantamento da
 * Fase 2).
 */
@Service
public class FechamentoPedidoDevolucaoCompraService {

    private static final int LARGURA_TEXTO_DEFEITO = 36;
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final VinculoFichaPedidoDevolucaoRepository vinculoRepository;
    private final FichaTecnicaRepository fichaTecnicaRepository;
    private final ArquivamentoFichaService arquivamentoFichaService;

    public FechamentoPedidoDevolucaoCompraService(VinculoFichaPedidoDevolucaoRepository vinculoRepository,
                                                   FichaTecnicaRepository fichaTecnicaRepository,
                                                   ArquivamentoFichaService arquivamentoFichaService) {
        this.vinculoRepository = vinculoRepository;
        this.fichaTecnicaRepository = fichaTecnicaRepository;
        this.arquivamentoFichaService = arquivamentoFichaService;
    }

    /**
     * @param tipoDocumento sigla do tipo de NF final (ex. {@code "DC"}), usada no append do texto
     *                      de defeito
     * @param evento        evento 15 ({@link EventoFicha#DEVOLUCAO_COMPRA}), 20 ou 23 conforme o
     *                      {@code STIPDOC} da NF final — resolvido por quem chama
     * @throws RegraNegocioException se o pedido já estiver fechado
     */
    @Transactional
    public void fechar(PedidoDevolucaoCompra pedido, Long numeroNotaFiscal, String serieNotaFiscal,
                        String tipoDocumento, EventoFicha evento, String usuario) {
        if (pedido.isFechado()) {
            throw new RegraNegocioException("Pedido de devolucao de compra ja esta fechado");
        }
        pedido.setNumeroNotaFiscal(numeroNotaFiscal);
        pedido.setSerieNotaFiscal(serieNotaFiscal);
        pedido.setFechado(true);
        pedido.setDataFechamento(LocalDateTime.now());

        for (FichaTecnica ficha : fichasParaFechar(pedido)) {
            ficha.setTextoDefeito(anexarInfoNotaFiscal(ficha.getTextoDefeito(), tipoDocumento, numeroNotaFiscal));
            arquivamentoFichaService.arquivar(ficha, evento, StatusFicha.ENCERRADA,
                    "Fechamento do pedido de devolucao de compra " + pedido.getId(), usuario);
        }
    }

    /** Passo 1 (SFICHATEC legado) tem precedência sobre o passo 2 (PDEVFICHAT), replicando a ordem do §9.3. */
    private List<FichaTecnica> fichasParaFechar(PedidoDevolucaoCompra pedido) {
        if (pedido.getFichaTecnicaUnicaLegado() != null) {
            return fichaTecnicaRepository.findById(pedido.getFichaTecnicaUnicaLegado()).map(List::of)
                    .orElseThrow(() -> new RegraNegocioException(
                            "Ficha tecnica (SFICHATEC legado) nao encontrada: " + pedido.getFichaTecnicaUnicaLegado()));
        }
        List<VinculoFichaPedidoDevolucao> vinculos = vinculoRepository.findByPedidoId(pedido.getId());
        return vinculos.stream()
                .map(v -> fichaTecnicaRepository.findById(v.getFichaTecnicaId())
                        .orElseThrow(() -> new RegraNegocioException("Ficha tecnica nao encontrada: " + v.getFichaTecnicaId())))
                .toList();
    }

    private String anexarInfoNotaFiscal(String textoDefeitoAtual, String tipoDocumento, Long numeroNotaFiscal) {
        String base = textoDefeitoAtual == null ? "" : textoDefeitoAtual;
        String truncadoOuPreenchido = base.length() >= LARGURA_TEXTO_DEFEITO
                ? base.substring(0, LARGURA_TEXTO_DEFEITO)
                : String.format("%-" + LARGURA_TEXTO_DEFEITO + "s", base);
        String numeroFormatado = String.format("%06d", numeroNotaFiscal);
        return truncadoOuPreenchido + tipoDocumento + " no." + numeroFormatado + " em " + LocalDate.now().format(FORMATO_DATA);
    }
}
