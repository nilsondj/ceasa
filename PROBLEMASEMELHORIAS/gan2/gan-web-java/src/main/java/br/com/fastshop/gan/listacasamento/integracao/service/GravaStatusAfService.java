package br.com.fastshop.gan.listacasamento.integracao.service;

import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.domain.StatusEventoAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

/**
 * Registra um evento de status de AF na fila outbox — equivalente a {@code GravaStatusAF()}
 * (`ganlib3.prg:1115-1165`). Ver
 * docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seção 2.1.
 *
 * <p><b>Correção estrutural em relação ao legado</b> (achado 🔴 da Fase 2, §2.1): o legado lê o
 * estado do item do alias {@code lstcasam} "posicionado" no momento da chamada, sem validar que o
 * alias está de fato no registro certo — um bug de posicionamento em qualquer chamador gera um
 * registro de {@code LSTSTATUS} com dados de outro item, silenciosamente. Aqui o item e a lista são
 * recebidos explicitamente por parâmetro, eliminando essa classe de bug por construção.
 */
@Service
public class GravaStatusAfService {

    private final RegistroStatusAfRepository repository;

    public GravaStatusAfService(RegistroStatusAfRepository repository) {
        this.repository = repository;
    }

    public RegistroStatusAf registrar(ItemListaCasamento item, ListaCasamento lista, StatusEventoAf status) {
        RegistroStatusAf registro = new RegistroStatusAf();
        registro.setItemListaId(item.getId());
        registro.setCodigoListaSite(lista.getCodigoSite());
        registro.setCodigoProdutoSite(item.getCodigoProduto());
        registro.setSequencia(item.getSequencia());
        registro.setStatus(status);
        registro.setCodigoPedidoGan(item.getPedidoVenda());
        registro.setCodigoNfVenda(item.getNotaFiscalVenda());
        registro.setAf(item.getAf());
        registro.setDataCriacao(LocalDateTime.now());
        registro.setEnviado(false);
        return repository.save(registro);
    }
}
