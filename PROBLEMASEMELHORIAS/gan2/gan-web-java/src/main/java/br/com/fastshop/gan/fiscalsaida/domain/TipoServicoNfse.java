package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * {@code FRSERV->GSERV} — subconjunto relevante à decisão de cancelamento automático de
 * {@code CancServNFServ()}. Ver
 * docs-claude/business-rules/02d-nfse-rps-complementares.md, seção "Regras de cancelamento por
 * tipo de serviço".
 */
public enum TipoServicoNfse {
    /** Suporte Digital. */
    SUPORTE_DIGITAL,
    /** NIO — Nota de Instalação e Orçamento. */
    NIO,
    /** FastPrime. */
    FAST_PRIME,
    /** Instalação. */
    INSTALACAO,
    /** Garantia, Seguro, Habilitação, Market Place e demais tipos não listados individualmente. */
    OUTRO
}
