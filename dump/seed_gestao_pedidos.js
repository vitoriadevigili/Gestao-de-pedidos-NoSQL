/*
 * Seed do banco gestao_pedidos (MongoDB).
 *
 * Migração dos dados de dump_gestao_pedidos.sql (Fase 1, PostgreSQL) para o modelo de documentos:
 *   usuario                      -> usuarios
 *   cliente + endereco           -> clientes  (endereço embutido)
 *   produto                      -> produtos
 *   pedido + produto_pedido      -> pedidos   (itens embutidos, com o nome do produto)
 *
 * Os ids numéricos do PostgreSQL viram ObjectId. O mapeamento id antigo -> ObjectId é feito
 * dentro do script, para montar as referências (usuarioId, clienteId, produtoId).
 *
 * ATENÇÃO: o script apaga as coleções antes de inserir (pode ser executado várias vezes).
 *
 * Como executar (com o container do docker-compose rodando; a pasta dump/ é montada em /dump):
 *   docker exec gestao-pedidos-mongo mongosh gestao_pedidos --quiet /dump/seed_gestao_pedidos.js
 *
 * Ou, com o mongosh instalado na máquina:
 *   mongosh "mongodb://localhost:27017/gestao_pedidos?directConnection=true" dump/seed_gestao_pedidos.js
 */

const banco = db.getSiblingDB("gestao_pedidos");

// ---------------------------------------------------------------------------
// Dados de origem (exatamente como estão no dump SQL)
// ---------------------------------------------------------------------------

// usuario (id, email, nome, senha)
const usuariosSql = [
  [2, "teste@gmail.com", "Teste", "$2a$10$mnnEurrF6nYn4GjEg6n7Rebm6IRzBl3LduZQ9yzUWSLcMgacsCHES"],
];

// endereco (id, bairro, cep, cidade, estado, numero, rua)
// O endereço 1 não pertence a nenhum cliente e por isso não é migrado.
const enderecosSql = [
  [2, "Centro", "89120000", "Timbó", "SC", 1250, "Rua Germano Brandes"],
  [3, "Centro", "89802000", "Chapecó", "SC", 870, "Avenida Getúlio Dorneles Vargas"],
  [4, "Centro", "89201600", "Joinville", "SC", 540, "Rua XV de Novembro"],
  [5, "Costa e Silva", "89010201", "Joinville", "SC", 1320, "Rua Sete de Setembro"],
  [6, "Centro", "88502000", "Lages", "SC", 315, "Rua Coronel Córdova"],
  [7, "Centro", "89251600", "Jaraguá do Sul", "SC", 460, "Rua Reinoldo Rau"],
];

// cliente (id, ativo, cnpj, email, exige_nota_fiscal, nome, telefone, endereco_id, usuario_id)
const clientesSql = [
  [2, true, "10433218000193", "financeiro.timbo@lojaoastral.com.br", false, "CDC COMERCIO DE UTILIDADES LTDA", "47991599517", 2, 2],
  [3, true, "19600133000127", "astralchapeco@hotmail.com", true, "CH COMERCIO DE UTILIDADES LTDA", "4733820431", 3, 2],
  [4, true, "89083863000183", "contato@cncomercio.com.br", true, "CN COMERCIO DE UTILIDADES LTDA", "4732214900", 4, 2],
  [5, true, "79402654000100", "bazarjcs2@gmail.com", true, "COMERCIAL COSTA E SILVA LTDA", "4733221845", 5, 2],
  [6, true, "23511615000188", "lojaoastrallages@yahoo.com.br", true, "COMERCIAL MCD LTDA EEP", "4932233227", 6, 2],
  [7, true, "59407816000187", "financeiro@emporioastral.com.br", false, "EMPORIO ASTRAL UTILIDADES LTDA", "4736342278", 7, 2],
];

// produto (id, ativo, nome, valor_base, usuario_id)
const produtosSql = [
  [3, true, "ALMOCHAVEIRO", "7.00", 2],
  [4, true, "ENFEITE DE PORTA", "4.00", 2],
  [5, true, "ESTOJO NECESSAIRE TAM G", "22.00", 2],
  [6, true, "PORTA TERÇO (chaveiro)", "10.00", 2],
  [12, true, "PESO FERRADURA", "9.00", 2],
  [15, true, "PESOS DE PORTA SAQUINHO GR", "11.00", 2],
  [16, true, "protetor de porta 80cm", "15.00", 2],
  [18, true, "ESTOJO NECESSAIRE TAM P", "18.00", 2],
  [19, true, "PESO DE PORTA QUADRADO(SUBLIMADO)", "4.20", 2],
  [21, true, "ESTOJO NECESSAIRE TAM M", "20.00", 2],
];

// pedido (id, data, valor_total, cliente_id, usuario_id)
const pedidosSql = [
  [1, "2026-06-05", "450.00", 3, 2],
  [2, "2026-08-07", "400.00", 7, 2],
  [3, "2026-07-23", "1100.00", 2, 2],
  [4, "2026-09-10", "1080.00", 5, 2],
  [6, "2026-09-25", "400.00", 7, 2],
];

// produto_pedido (id, quantidade, valor_unitario, pedido_id, produto_id)
const itensSql = [
  [1, 20, "20.00", 1, 18],
  [2, 10, "5.00", 1, 4],
  [3, 10, "22.00", 2, 5],
  [4, 10, "18.00", 2, 18],
  [5, 100, "11.00", 3, 15],
  [6, 60, "18.00", 4, 18],
  [9, 10, "22.00", 6, 21],
  [10, 10, "18.00", 6, 18],
];

// ---------------------------------------------------------------------------
// Limpeza e índices
// ---------------------------------------------------------------------------

["usuarios", "clientes", "produtos", "pedidos"].forEach((colecao) => banco.getCollection(colecao).drop());

// Mesmos nomes e chaves que o Spring Data cria a partir das anotações das entidades,
// para não haver conflito quando a aplicação subir com auto-index-creation.
banco.usuarios.createIndex({ email: 1 }, { name: "email", unique: true });
banco.clientes.createIndex({ usuarioId: 1, ativo: 1 }, { name: "usuario_ativo" });
banco.produtos.createIndex({ usuarioId: 1, ativo: 1 }, { name: "usuario_ativo" });
banco.pedidos.createIndex({ usuarioId: 1, data: -1 }, { name: "usuario_data" });
banco.pedidos.createIndex({ "itens.produtoId": 1 }, { name: "itens_produto" });
banco.pedidos.createIndex({ clienteId: 1 }, { name: "clienteId" });

// ---------------------------------------------------------------------------
// Conversão
// ---------------------------------------------------------------------------

// Datas são gravadas à meia-noite UTC, como a aplicação faz com LocalDate (MongoConfig)
const dataUtc = (texto) => new Date(texto + "T00:00:00Z");

// id antigo (PostgreSQL) -> ObjectId novo
const idUsuario = {};
const idCliente = {};
const idProduto = {};

usuariosSql.forEach(([id, email, nome, senha]) => {
  idUsuario[id] = new ObjectId();
  banco.usuarios.insertOne({ _id: idUsuario[id], nome, email, senha });
});

const enderecoPorId = {};
enderecosSql.forEach(([id, bairro, cep, cidade, estado, numero, rua]) => {
  enderecoPorId[id] = { rua, numero, bairro, cidade, estado, cep };
});

banco.clientes.insertMany(clientesSql.map(([id, ativo, cnpj, email, exigeNotaFiscal, nome, telefone, enderecoId, usuarioId]) => {
  idCliente[id] = new ObjectId();
  return {
    _id: idCliente[id],
    nome,
    cnpj,
    telefone,
    email,
    exigeNotaFiscal,
    ativo,
    endereco: enderecoPorId[enderecoId],
    usuarioId: idUsuario[usuarioId],
  };
}));

const nomeProduto = {};
banco.produtos.insertMany(produtosSql.map(([id, ativo, nome, valorBase, usuarioId]) => {
  idProduto[id] = new ObjectId();
  nomeProduto[id] = nome;
  return {
    _id: idProduto[id],
    nome,
    valorBase: NumberDecimal(valorBase),
    ativo,
    usuarioId: idUsuario[usuarioId],
  };
}));

banco.pedidos.insertMany(pedidosSql.map(([id, data, valorTotal, clienteId, usuarioId]) => {
  const itens = itensSql
    .filter(([, , , pedidoId]) => pedidoId === id)
    .map(([, quantidade, valorUnitario, , produtoId]) => ({
      produtoId: idProduto[produtoId],
      nomeProduto: nomeProduto[produtoId],
      quantidade,
      valorUnitario: NumberDecimal(valorUnitario),
    }));

  // Confere se o total do dump bate com a soma dos itens (em centavos, para evitar erro de ponto flutuante)
  const somaCentavos = itens.reduce(
    (soma, item) => soma + Math.round(parseFloat(item.valorUnitario.toString()) * 100) * item.quantidade, 0);
  if (somaCentavos !== Math.round(parseFloat(valorTotal) * 100)) {
    print(`AVISO: pedido ${id} tem valor_total ${valorTotal}, mas a soma dos itens é ${(somaCentavos / 100).toFixed(2)}`);
  }

  return {
    _id: new ObjectId(),
    data: dataUtc(data),
    valorTotal: NumberDecimal(valorTotal),
    clienteId: idCliente[clienteId],
    usuarioId: idUsuario[usuarioId],
    itens,
  };
}));

// ---------------------------------------------------------------------------
// Resumo
// ---------------------------------------------------------------------------

print("Seed concluído no banco gestao_pedidos:");
["usuarios", "clientes", "produtos", "pedidos"].forEach((colecao) =>
  print(`  ${colecao.padEnd(9)} ${banco.getCollection(colecao).countDocuments()} documento(s)`));
