package br.com.fastshop.gan.listacasamento.homologacao.service;

import br.com.fastshop.gan.listacasamento.homologacao.domain.RegistroCodigoBarras;
import org.springframework.stereotype.Service;

/**
 * Resolve qual EAN usar para um produto — equivalente a {@code Retorna_EAN()}
 * (`ganlib4.prg:57731-58007`), chamada em dezenas de pontos de impressão fiscal, EDI e PDV. Ver
 * docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md, seção 4.1.
 */
@Service
public class ResolucaoEanService {

    /**
     * @param paraPedidoCompra {@code true} para EDI de pedido de compra ao fornecedor (o
     *                          fornecedor espera o código que ele mesmo emitiu)
     */
    public String resolver(RegistroCodigoBarras registro, boolean paraPedidoCompra) {
        String comercial = registro.getCodigoBarraComercial();
        String original = registro.getCodigoBarraOriginalFabricante();
        boolean temOriginal = original != null && !original.isEmpty();

        if (registro.isReetiquetado() && temOriginal) {
            return paraPedidoCompra ? original : comercial;
        }
        if (temOriginal && !original.equals(comercial)) {
            return original;
        }
        return comercial;
    }
}
