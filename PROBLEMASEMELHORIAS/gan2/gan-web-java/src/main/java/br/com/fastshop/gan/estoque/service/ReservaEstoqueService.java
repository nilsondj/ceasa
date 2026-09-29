package br.com.fastshop.gan.estoque.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.ReservaEstoque;
import br.com.fastshop.gan.estoque.repository.EstoqueRepository;
import br.com.fastshop.gan.estoque.repository.ReservaEstoqueRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reserva de estoque para pedido/venda futura — equivalente a {@code postReservation}/
 * {@code deleteReservation}/{@code LibReserva} no legado.
 * Ver docs-claude/business-rules/03c-custo-medio-reserva-inventario.md.
 *
 * <p>Simplificação deliberada em relação ao legado (documentada em {@link ReservaEstoque}):
 * uma única política de expiração configurável, em vez das ~10 regras por tipo/sessão/tabela/
 * filial de {@code res_tecn.prg}.
 */
@Service
public class ReservaEstoqueService {

    private final EstoqueRepository estoqueRepository;
    private final ReservaEstoqueRepository reservaRepository;
    private final long horasValidadePadrao;

    public ReservaEstoqueService(EstoqueRepository estoqueRepository,
                                  ReservaEstoqueRepository reservaRepository,
                                  @Value("${gan.estoque.reserva.horas-validade-padrao:24}")
                                  long horasValidadePadrao) {
        this.estoqueRepository = estoqueRepository;
        this.reservaRepository = reservaRepository;
        this.horasValidadePadrao = horasValidadePadrao;
    }

    @Transactional
    public ReservaEstoque reservar(Estoque estoque, BigDecimal quantidade, String referenciaPedido) {
        if (quantidade == null || quantidade.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RegraNegocioException("Quantidade da reserva deve ser positiva");
        }
        if (estoque.getQuantidadeDisponivel().compareTo(quantidade) < 0) {
            throw new RegraNegocioException(
                    "Saldo disponível insuficiente para reserva (disponível: "
                    + estoque.getQuantidadeDisponivel() + ", solicitado: " + quantidade + ")");
        }

        LocalDateTime agora = LocalDateTime.now();
        ReservaEstoque reserva = new ReservaEstoque();
        reserva.setEstoque(estoque);
        reserva.setQuantidade(quantidade);
        reserva.setReferenciaPedido(referenciaPedido);
        reserva.setDataCriacao(agora);
        reserva.setDataExpiracao(agora.plusHours(horasValidadePadrao));

        estoque.setQuantidadeReservada(estoque.getQuantidadeReservada().add(quantidade));
        estoqueRepository.save(estoque);

        return reservaRepository.save(reserva);
    }

    @Transactional
    public void liberar(ReservaEstoque reserva) {
        if (reserva.isLiberada()) {
            return;
        }
        Estoque estoque = reserva.getEstoque();
        estoque.setQuantidadeReservada(estoque.getQuantidadeReservada().subtract(reserva.getQuantidade()));
        estoqueRepository.save(estoque);

        reserva.setLiberada(true);
        reserva.setDataLiberacao(LocalDateTime.now());
        reservaRepository.save(reserva);
    }

    /**
     * Busca a reserva e libera na mesma transação — {@code reserva.getEstoque()} dentro de
     * {@link #liberar} é uma associação {@code @ManyToOne(fetch = LAZY)}; se a busca (via
     * {@code findById}) rodar numa transação separada da liberação (como acontecia em
     * {@code ReservaController.liberar} antes desta correção — cada uma delas por si só é
     * transacional, mas nada as amarrava numa única transação), a entidade retornada já está
     * desanexada quando {@code liberar} tenta acessar o proxy, e o Hibernate lança
     * {@code LazyInitializationException} — bug real confirmado por um teste que quebra
     * deliberadamente a transação do teste em duas, para reproduzir o comportamento de produção
     * (ver {@code EstoqueControllerIT}). Buscar e liberar aqui, na mesma transação, resolve.
     */
    @Transactional
    public ReservaEstoque liberarPorId(Long id) {
        ReservaEstoque reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Reserva não encontrada: " + id));
        liberar(reserva);
        return reserva;
    }

    /** Libera em lote todas as reservas expiradas ainda não liberadas — candidato a rodar
     *  periodicamente (ex.: {@code @Scheduled}), não acionado automaticamente nesta versão. */
    @Transactional
    public int liberarExpiradas() {
        List<ReservaEstoque> expiradas = reservaRepository.buscarExpiradasNaoLiberadas(LocalDateTime.now());
        expiradas.forEach(this::liberar);
        return expiradas.size();
    }
}
