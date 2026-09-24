package br.com.fastshop.gan.diversos.correio.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.correio.domain.ItemReservaPostal;
import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import br.com.fastshop.gan.diversos.correio.repository.ObjetoPostalRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reserva o objeto postal disponível mais antigo para cada NF de um romaneio — equivalente ao
 * bloco de "Ajustes Romaneio" de `gan_23f.prg:21806-21916`. Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 2.2.
 *
 * <p><b>Correção estrutural deliberada (achado 🔴 da Fase 2)</b>: se qualquer NF do romaneio não
 * conseguir objeto disponível, o legado reverte todas as reservas já feitas nesta rodada — mas, no
 * caminho Oracle, a reversão é feita em **dois `Query()`/`commit()` separados** (um `DELETE`
 * seguido de um `UPDATE`), sem transação atômica entre eles; uma falha no meio pode deixar o
 * romaneio parcialmente revertido. Esta reescrita executa {@link #reservarRomaneio} inteiro dentro
 * de uma única transação (`@Transactional`) — uma falha em qualquer NF lança exceção e desfaz
 * **todas** as reservas já feitas na mesma chamada, atomicamente, tornando essa classe de bug
 * estruturalmente impossível.
 */
@Service
public class ReservaObjetoPostalService {

    private final ObjetoPostalRepository repository;

    public ReservaObjetoPostalService(ObjetoPostalRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public List<ObjetoPostal> reservarRomaneio(Integer empresa, String filial, Long romaneio, LocalDate data,
                                                List<ItemReservaPostal> itens) {
        List<ObjetoPostal> reservados = new ArrayList<>();
        for (ItemReservaPostal item : itens) {
            ObjetoPostal disponivel = repository
                    .findFirstByFilialObjetoAndTipoAndNumeroDocumentoOrderByNumeroSequencialAsc(filial, item.tipo(), 0L)
                    .orElseThrow(() -> new RegraNegocioException(
                            "Nenhum objeto postal disponivel para o tipo " + item.tipo() + " na filial " + filial));
            disponivel.setEmpresa(empresa);
            disponivel.setFilial(filial);
            disponivel.setNumeroDocumento(item.numeroDocumento());
            disponivel.setSerie(item.serie());
            disponivel.setPeso(item.peso());
            disponivel.setValor(item.valor());
            disponivel.setRomaneio(romaneio);
            disponivel.setData(data);
            reservados.add(repository.save(disponivel));
        }
        return reservados;
    }
}
