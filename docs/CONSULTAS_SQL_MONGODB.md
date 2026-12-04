# Consultas: SQL (Fase 1) × MongoDB (Fase 2)

Cada operação da aplicação, como era no PostgreSQL e como ficou no MongoDB.

- **SQL:** na Fase 1 as consultas eram geradas pelo JPA/Hibernate e o dashboard calculava os totais em Java. A coluna SQL mostra o SQL equivalente ao que a aplicação fazia.
- **MongoDB:** consultas executadas pelos repositórios (`MongoRepository`, `MongoTemplate` e `Aggregation`), escritas aqui na sintaxe do `mongosh`. `:usuario`, `:cliente` etc. são os parâmetros.

Os nomes de classe entre parênteses indicam onde cada consulta está no backend.

## Modelo

| PostgreSQL (tabelas) | MongoDB (coleções) |
| --- | --- |
| `usuario` | `usuarios` |
| `cliente` + `endereco` (FK `endereco_id`) | `clientes`, com `endereco` **embutido** |
| `produto` | `produtos` |
| `pedido` + `produto_pedido` (FK `pedido_id`) | `pedidos`, com `itens` **embutidos** (cada item guarda o nome do produto) |
| chaves estrangeiras e `ON DELETE` | ids de referência (`usuarioId`, `clienteId`, `produtoId`); integridade garantida nos services |
| `id` com `IDENTITY` (1, 2, 3...) | `_id` com `ObjectId` |

## Autenticação e usuário

### Login / buscar usuário por e-mail (`UsuarioRepository.findByEmail`)

```sql
SELECT * FROM usuario WHERE email = :email;
```

```js
db.usuarios.findOne({ email: :email })
```

### E-mail já cadastrado (`UsuarioRepository.existsByEmail`)

```sql
SELECT EXISTS (SELECT 1 FROM usuario WHERE email = :email);
```

```js
db.usuarios.countDocuments({ email: :email }, { limit: 1 }) > 0
```

A unicidade é garantida por um índice único nos dois bancos (`UNIQUE (email)` / `{ email: 1 }, { unique: true }`).

## Clientes

### Listar clientes do usuário, com endereço (`ClienteRepository.findAllByUsuarioId`)

```sql
SELECT c.*, e.*
FROM cliente c
JOIN endereco e ON e.id = c.endereco_id
WHERE c.usuario_id = :usuario;
```

```js
db.clientes.find({ usuarioId: :usuario })
```

O endereço vem dentro do documento, sem junção.

### Clientes ativos (`ClienteRepository.findAllByUsuarioIdAndAtivoIsTrue`)

```sql
SELECT * FROM cliente WHERE usuario_id = :usuario AND ativo = true;
```

```js
db.clientes.find({ usuarioId: :usuario, ativo: true })   // índice { usuarioId: 1, ativo: 1 }
```

### Cadastrar cliente (`ClienteService.salvar`)

```sql
INSERT INTO endereco (rua, numero, bairro, cidade, estado, cep) VALUES (...) RETURNING id;
INSERT INTO cliente (nome, cnpj, ..., endereco_id, usuario_id) VALUES (..., :endereco, :usuario);
```

```js
db.clientes.insertOne({
  nome: "...", cnpj: "...", telefone: "...", email: "...", exigeNotaFiscal: true, ativo: true,
  endereco: { rua: "...", numero: 100, bairro: "...", cidade: "...", estado: "SC", cep: "..." },
  usuarioId: :usuario
})
```

Duas inserções em duas tabelas viram uma inserção de um documento.

### Excluir cliente (`ClienteService.deletar`)

```sql
-- bloqueado pela FK se houver pedido; a aplicação verificava antes:
SELECT EXISTS (SELECT 1 FROM pedido WHERE cliente_id = :cliente);
DELETE FROM cliente  WHERE id = :cliente;
DELETE FROM endereco WHERE id = :endereco;
```

```js
db.pedidos.countDocuments({ clienteId: :cliente }, { limit: 1 }) > 0   // se houver, responde 409
db.clientes.deleteOne({ _id: :cliente })                                 // o endereço sai junto
```

## Produtos

### Listar / ativos (`ProdutoRepository`)

```sql
SELECT * FROM produto WHERE usuario_id = :usuario;
SELECT * FROM produto WHERE usuario_id = :usuario AND ativo = true;
```

```js
db.produtos.find({ usuarioId: :usuario })
db.produtos.find({ usuarioId: :usuario, ativo: true })
```

### Produto usado em algum pedido (`PedidoRepository.existsByItensProdutoId`)

```sql
SELECT EXISTS (SELECT 1 FROM produto_pedido WHERE produto_id = :produto);
```

```js
db.pedidos.countDocuments({ "itens.produtoId": :produto }, { limit: 1 }) > 0   // índice { "itens.produtoId": 1 }
```

A consulta procura dentro do array de itens de cada pedido.

## Pedidos

### Cadastrar pedido (`PedidoService.salvar`)

```sql
INSERT INTO pedido (data, cliente_id, usuario_id) VALUES (:data, :cliente, :usuario) RETURNING id;
INSERT INTO produto_pedido (pedido_id, produto_id, quantidade, valor_unitario) VALUES (:pedido, ...);  -- um por item
UPDATE pedido SET valor_total = :total WHERE id = :pedido;
```

```js
db.pedidos.insertOne({
  data: ISODate("2026-11-30"), valorTotal: NumberDecimal("350.00"),
  clienteId: :cliente, usuarioId: :usuario,
  itens: [
    { produtoId: :produto1, nomeProduto: "...", quantidade: 2, valorUnitario: NumberDecimal("100.00") },
    { produtoId: :produto2, nomeProduto: "...", quantidade: 1, valorUnitario: NumberDecimal("150.00") }
  ]
})
```

Várias instruções, que precisavam de transação, viram uma única gravação, atômica por ser um só documento.

### Buscar pedido com itens (`PedidoRepository.findByUsuarioIdAndId`)

```sql
SELECT * FROM pedido WHERE id = :pedido AND usuario_id = :usuario;
SELECT pp.*, p.nome
FROM produto_pedido pp
JOIN produto p ON p.id = pp.produto_id
WHERE pp.pedido_id = :pedido;
```

```js
db.pedidos.findOne({ _id: :pedido, usuarioId: :usuario })
```

### Listar pedidos com filtros (`PedidoRepositoryCustomImpl.buscarComFiltros`, `PedidoCriteria`)

```sql
SELECT * FROM pedido
WHERE usuario_id = :usuario
  AND data BETWEEN :inicio AND :fim   -- opcional
  AND cliente_id = :cliente;          -- opcional
```

```js
db.pedidos.find({
  usuarioId: :usuario,
  data: { $gte: :inicio, $lte: :fim },   // opcional
  clienteId: :cliente                    // opcional
})                                       // índice { usuarioId: 1, data: -1 }
```

### Excluir pedido (`PedidoService.deletar`)

```sql
DELETE FROM produto_pedido WHERE pedido_id = :pedido;
DELETE FROM pedido WHERE id = :pedido;
```

```js
db.pedidos.deleteOne({ _id: :pedido })   // os itens saem junto
```

## Exclusão de conta (`UsuarioService.excluirConta`)

```sql
BEGIN;
DELETE FROM produto_pedido
 WHERE pedido_id  IN (SELECT id FROM pedido  WHERE usuario_id = :usuario)
    OR produto_id IN (SELECT id FROM produto WHERE usuario_id = :usuario);
DELETE FROM pedido  WHERE usuario_id = :usuario;
DELETE FROM cliente WHERE usuario_id = :usuario;   -- antes, guarda os endereco_id
DELETE FROM endereco WHERE id IN (:enderecos);
DELETE FROM produto WHERE usuario_id = :usuario;
DELETE FROM usuario WHERE id = :usuario;
COMMIT;
```

```js
const sessao = db.getMongo().startSession();
sessao.startTransaction();
const banco = sessao.getDatabase("gestao_pedidos");
banco.pedidos.deleteMany({ usuarioId: :usuario });    // itens embutidos
banco.clientes.deleteMany({ usuarioId: :usuario });   // endereços embutidos
banco.produtos.deleteMany({ usuarioId: :usuario });
banco.usuarios.deleteOne({ _id: :usuario });
sessao.commitTransaction();
```

É a única operação que grava em mais de uma coleção, por isso é a única que usa transação. Isso exige o replica set do `docker-compose.yml`.

## Dashboard (`DashboardRepository`)

Na Fase 1, o dashboard carregava os pedidos do período e calculava em Java, e no top produtos fazia uma consulta de itens para cada pedido (N+1). Na Fase 2, cada cálculo é uma agregação executada no banco.

### Cards de resumo (`resumirPeriodo`)

```sql
SELECT COALESCE(SUM(valor_total), 0)  AS faturamento,
       COUNT(*)                       AS pedidos,
       COUNT(DISTINCT cliente_id)     AS clientes
FROM pedido
WHERE usuario_id = :usuario AND data BETWEEN :inicio AND :fim;
```

```js
db.pedidos.aggregate([
  { $match: { usuarioId: :usuario, data: { $gte: :inicio, $lte: :fim } } },
  { $group: { _id: null,
              faturamento: { $sum: "$valorTotal" },
              pedidos: { $sum: 1 },
              clientes: { $addToSet: "$clienteId" } } },
  { $project: { faturamento: 1, pedidos: 1, clientes: { $size: "$clientes" } } }
])
```

Executada para o período atual e para o anterior, para calcular o crescimento.

### Evolução do faturamento (`faturamentoPorPeriodo`)

```sql
SELECT to_char(data, 'YYYY-MM') AS periodo, SUM(valor_total) AS faturamento
FROM pedido
WHERE usuario_id = :usuario AND data BETWEEN :inicio AND :fim
GROUP BY periodo;
```

```js
db.pedidos.aggregate([
  { $match: { usuarioId: :usuario, data: { $gte: :inicio, $lte: :fim } } },
  { $group: { _id: { $dateToString: { date: "$data", format: "%Y-%m" } },   // "%Y-%m-%d" para até 30 dias
              faturamento: { $sum: "$valorTotal" } } }
])
```

### Últimos pedidos (`ultimosPedidos`)

```sql
SELECT p.id, c.nome AS nome_cliente, p.data, p.valor_total
FROM pedido p
JOIN cliente c ON c.id = p.cliente_id
WHERE p.usuario_id = :usuario AND p.data BETWEEN :inicio AND :fim
ORDER BY p.data DESC
LIMIT 10;
```

```js
db.pedidos.aggregate([
  { $match: { usuarioId: :usuario, data: { $gte: :inicio, $lte: :fim } } },
  { $sort: { data: -1, _id: -1 } },
  { $limit: 10 },
  { $lookup: { from: "clientes", localField: "clienteId", foreignField: "_id", as: "cliente" } },
  { $unwind: { path: "$cliente", preserveNullAndEmptyArrays: true } },
  { $project: { data: 1, valorTotal: 1, nomeCliente: "$cliente.nome" } }
])
```

O `$lookup` é o equivalente ao `JOIN`, e roda só para os 10 pedidos que restam depois do `$limit`.

### Produtos mais vendidos (`produtosMaisVendidos`)

```sql
SELECT pr.nome, SUM(pp.quantidade) AS quantidade
FROM pedido p
JOIN produto_pedido pp ON pp.pedido_id = p.id
JOIN produto pr        ON pr.id = pp.produto_id
WHERE p.usuario_id = :usuario AND p.data BETWEEN :inicio AND :fim
GROUP BY pr.id, pr.nome
ORDER BY quantidade DESC, pr.nome
LIMIT 3;
```

```js
db.pedidos.aggregate([
  { $match: { usuarioId: :usuario, data: { $gte: :inicio, $lte: :fim } } },
  { $unwind: "$itens" },                                       // um documento por item
  { $group: { _id: "$itens.produtoId",
              quantidade: { $sum: "$itens.quantidade" },
              nomeProduto: { $last: "$itens.nomeProduto" } } },
  { $sort: { quantidade: -1, nomeProduto: 1 } },
  { $limit: 3 },
  { $lookup: { from: "produtos", localField: "_id", foreignField: "_id", as: "produto" } }
])
```

O `$unwind` "abre" o array de itens. É o que substitui a junção com a tabela `produto_pedido`.

## Índices

| PostgreSQL | MongoDB | Atende |
| --- | --- | --- |
| `PRIMARY KEY (id)` em cada tabela | `_id` (automático) | buscas por id |
| `UNIQUE (email)` | `{ email: 1 }` único | login, e-mail duplicado |
| (sem índice) | `{ usuarioId: 1, ativo: 1 }` em `clientes` e `produtos` | listagens por usuário / ativos |
| (sem índice) | `{ usuarioId: 1, data: -1 }` em `pedidos` | listagem, filtros por período e dashboard |
| (sem índice) | `{ clienteId: 1 }` em `pedidos` | bloquear exclusão de cliente, filtro por cliente |
| `UNIQUE (pedido_id, produto_id)` | (validação no service) | produto repetido no pedido |
| (sem índice) | `{ "itens.produtoId": 1 }` em `pedidos` | bloquear exclusão de produto |

Para ver se uma consulta usa índice, rode no `mongosh`: `db.pedidos.find({...}).explain()`. Se aparecer `IXSCAN`, ela usou índice; se aparecer `COLLSCAN`, leu a coleção inteira.
