# Gestão de Pedidos: PostgreSQL (Fase 1) × MongoDB (Fase 2)

Principais diferenças entre a versão relacional da aplicação e a versão com MongoDB, e um roteiro para o vídeo de apresentação (até 12 minutos).

- Documentos de apoio: [`PLANO_MIGRACAO_MONGODB.md`](PLANO_MIGRACAO_MONGODB.md) (plano e decisões), [`CONSULTAS_SQL_MONGODB.md`](CONSULTAS_SQL_MONGODB.md) (cada consulta em SQL e em MongoDB) e [`ROTEIRO_TESTES.md`](ROTEIRO_TESTES.md).
- Comparação no código: `git diff a4fa688` (último commit da Fase 1) mostra todas as mudanças.

---

## 1. Resumo

A aplicação continua igual para o usuário: mesmas telas, mesmos endpoints e mesmas regras de negócio. O que mudou foi o banco e a forma de modelar e consultar os dados.

- **Modelo de documentos:** dados que eram sempre lidos juntos passaram a ser gravados juntos (endereço dentro do cliente, itens dentro do pedido).
- **Integridade:** o que o PostgreSQL garantia sozinho (chaves estrangeiras, `CASCADE`) passou a ser responsabilidade da aplicação.
- **Dashboard:** os cálculos, que eram feitos em Java, passaram a ser agregações executadas no banco.

| | Fase 1 (PostgreSQL) | Fase 2 (MongoDB) |
| --- | --- | --- |
| Arquivos Java alterados | | 42 (+671 / −468 linhas) |
| Arquivos do frontend alterados | | 20 (+66 / −31 linhas) |
| Tabelas / coleções | 6 tabelas | 4 coleções |
| Repositórios | 6 (`JpaRepository`) | 4 (`MongoRepository`) + 1 de agregações |
| Endpoints da API | 27 | 27 (mesmas URLs) |

---

## 2. Diferenças principais

| Tema | PostgreSQL (Fase 1) | MongoDB (Fase 2) |
| --- | --- | --- |
| **Modelo** | Relacional: tabelas, linhas e colunas | Documentos JSON (BSON) agrupados em coleções |
| **Estrutura** | Schema fixo (`CREATE TABLE`), criado pelo Hibernate (`ddl-auto: update`) | Sem schema no banco; a estrutura é definida pelas classes `@Document` |
| **Relacionamentos 1:1 e 1:N** | Tabelas separadas + `JOIN` (`cliente` ↔ `endereco`, `pedido` ↔ `produto_pedido`) | **Embutidos** no documento (`cliente.endereco`, `pedido.itens[]`) |
| **Relacionamentos N:1** | Chave estrangeira (`cliente_id`, `usuario_id`) | **Referência** por id (`clienteId`, `usuarioId`, gravados como `ObjectId`) |
| **Identificadores** | `Integer` gerado por sequência (`IDENTITY`): 1, 2, 3… | `ObjectId` (24 caracteres hexadecimais), trafegado como `String` |
| **Integridade referencial** | FK impede excluir cliente/produto em uso; `CASCADE` | Verificada nos services (`existsByClienteId`, `existsByItensProdutoId`); exclusão em cascata manual |
| **Transações** | Sempre disponíveis | Só em **replica set**; usadas apenas na exclusão de conta. As demais operações gravam um documento só, o que já é atômico |
| **Consultas** | JPQL / SQL gerado pelo Hibernate, `Specification` (Criteria API) | Métodos derivados do Spring Data, `MongoTemplate` + `Criteria` |
| **Dashboard** | Carregava os pedidos e somava em Java (top produtos com consultas N+1) | **Aggregation Framework** (`$match`, `$group`, `$unwind`, `$lookup`) executado no banco |
| **Índices** | Só PK e `UNIQUE` | Índices compostos pensados para as consultas (`{usuarioId, data}`, `{itens.produtoId}`...) |
| **Valores monetários** | `numeric(10,2)` | `Decimal128` (configurado: o padrão do Spring seria gravar como texto) |
| **Infraestrutura** | PostgreSQL instalado na máquina | MongoDB 8 em Docker (`docker-compose.yml`), como replica set de um nó |
| **Carga de dados** | `psql -f dump_gestao_pedidos.sql` | Opção A: automática no 1º `docker compose up`. Opção B: `mongorestore` do `dump/gestao_pedidos.archive` |
| **Ferramenta visual** | pgAdmin / DBeaver | MongoDB Compass |

---

## 3. Modelagem: 6 tabelas → 4 coleções

```
PostgreSQL (schema gestao_pedidos)              MongoDB (banco gestao_pedidos)
├── usuario                                     ├── usuarios
├── cliente ──FK──> endereco                    ├── clientes   { ..., endereco: {...} }
├── endereco                                    │
├── produto                                     ├── produtos
├── pedido ──FK──> cliente, usuario             └── pedidos    { ..., clienteId, itens: [ {...} ] }
└── produto_pedido ──FK──> pedido, produto
```

### Por que embutir e por que referenciar

| Relação | Decisão | Motivo |
| --- | --- | --- |
| Cliente → Endereço (1:1) | Embutir | O endereço não existe sem o cliente e é sempre exibido junto |
| Pedido → Itens (1:N) | Embutir | O pedido é o agregado: itens são criados, alterados e excluídos junto com ele |
| Pedido → Cliente (N:1) | Referenciar | O cliente tem vida própria, é editado separadamente e é compartilhado por vários pedidos |
| Item → Produto (N:1) | Referenciar + copiar o nome | O id permite agrupar e validar a exclusão; o nome copiado preserva o histórico da venda |
| Todos → Usuário | Referenciar | Cada usuário só enxerga os próprios dados (`usuarioId` em todas as consultas) |

### Um pedido nas duas versões

**PostgreSQL:** 1 linha em `pedido` + 1 linha por item em `produto_pedido`. Para exibir o pedido são necessários `JOIN`s com `cliente` e `produto`.

```
pedido                                    produto_pedido
id | data       | valor_total | cliente_id   id | quantidade | valor_unitario | pedido_id | produto_id
 1 | 2026-06-05 |      450.00 |          3    1 |         20 |          20.00 |         1 |         18
                                               2 |         10 |           5.00 |         1 |          4
```

**MongoDB:** 1 documento, lido inteiro numa única consulta.

```js
{
  _id: ObjectId("6b109f6ac18ea5fea1455536"),
  data: ISODate("2026-06-05T00:00:00Z"),
  valorTotal: NumberDecimal("450.00"),
  clienteId: ObjectId("6b109f6ac18ea5fea1455527"),
  usuarioId: ObjectId("6b109f6ac18ea5fea1455525"),
  itens: [
    { produtoId: ObjectId("..."), nomeProduto: "ESTOJO NECESSAIRE TAM P", quantidade: 20, valorUnitario: NumberDecimal("20.00") },
    { produtoId: ObjectId("..."), nomeProduto: "ENFEITE DE PORTA",        quantidade: 10, valorUnitario: NumberDecimal("5.00") }
  ]
}
```

---

## 4. Mudanças no código (backend)

### 4.1 Dependências e configuração

```xml
<!-- Fase 1 -->
<artifactId>spring-boot-starter-data-jpa</artifactId>
<artifactId>postgresql</artifactId>

<!-- Fase 2 -->
<artifactId>spring-boot-starter-data-mongodb</artifactId>
```

```yaml
# Fase 1                                         # Fase 2
spring:                                          spring:
  datasource:                                      data:
    url: jdbc:postgresql://localhost:5432/...        mongodb:
  jpa:                                                 uri: mongodb://localhost:27017/gestao_pedidos?replicaSet=rs0&directConnection=true
    hibernate.ddl-auto: update                         auto-index-creation: true
```

A classe nova `config/MongoConfig` faz três coisas que o PostgreSQL resolvia sozinho:

- **Transações:** registra o `MongoTransactionManager`, para o `@Transactional` funcionar no MongoDB.
- **Valores monetários:** grava `BigDecimal` como `Decimal128`. Sem isso, o Spring grava o valor como **texto** (`"450.00"`) e as somas do dashboard não funcionam. Esse problema foi encontrado nos testes.
- **Datas:** grava `LocalDate` à meia-noite UTC, para os filtros por período não dependerem do fuso da máquina.

### 4.2 Entidades: `@Entity` → `@Document`

```java
// Fase 1: Pedido.java                              // Fase 2: Pedido.java
@Entity                                             @Document(collection = "pedidos")
@Table(name = "pedido")                             @CompoundIndex(name = "usuario_data",
public class Pedido {                                   def = "{ 'usuarioId': 1, 'data': -1 }")
    @Id                                             public class Pedido {
    @GeneratedValue(strategy = IDENTITY)                @Id
    private Integer id;                                 private String id;               // ObjectId

    @ManyToOne(fetch = FetchType.LAZY)                  @Field(targetType = FieldType.OBJECT_ID)
    @JoinColumn(name = "cliente_id")                    private String clienteId;        // referência
    private Cliente cliente;
                                                        private List<ItemPedido> itens;  // embutidos
    // itens ficavam em outra tabela:               }
    // ProdutoPedido (com @ManyToOne Pedido)
}
```

- `ProdutoPedido` (entidade com tabela própria) virou `ItemPedido`, uma classe simples **dentro** do pedido.
- `Endereco` deixou de ser entidade e passou a ser um objeto dentro do `Cliente`.

### 4.3 Repositórios

```java
// Fase 1
public interface PedidoRepository extends JpaRepository<Pedido, Integer>, JpaSpecificationExecutor<Pedido> {
    @Modifying
    @Query("delete from Pedido p where p.usuario.id = :usuarioId")
    void deleteAllByUsuarioId(@Param("usuarioId") Integer usuarioId);
}

// Fase 2
public interface PedidoRepository extends MongoRepository<Pedido, String>, PedidoRepositoryCustom {
    boolean existsByItensProdutoId(String produtoId);   // busca dentro do array de itens
    void deleteAllByUsuarioId(String usuarioId);        // sem @Query: o Spring gera o deleteMany
}
```

- **Removidos:** `EnderecoRepository` e `ProdutoPedidoRepository` (os dados agora estão embutidos) e `PedidoSpecification` (Criteria API do JPA).
- **Filtros dinâmicos:** a `PedidoSpecification` deu lugar à `PedidoCriteria`, que usa `Criteria` do MongoDB:

```java
// Fase 1: Specification (JPA)
predicado = builder.and(predicado, builder.between(root.get("data"), dataInicial, dataFinal));

// Fase 2: Criteria (MongoDB) -> { usuarioId: ..., data: { $gte: ..., $lte: ... } }
criteria = criteria.and("data").gte(dataInicial).lte(dataFinal);
```

### 4.4 Services: as regras que o banco fazia agora são da aplicação

**Criar pedido.** Antes: salvar o pedido, salvar cada item (um `INSERT` por item) e salvar o pedido de novo com o total. Agora: montar o documento completo em memória e gravar **uma vez**.

```java
// Fase 1                                          // Fase 2
pedidoRepository.save(pedido);                     for (ItemPedidoRequest itemRequest : request.itens()) {
BigDecimal valorTotal =                                pedido.getItens().add(item);   // em memória
    criarItens(pedido, request.itens(), usuario);  }
    // -> produtoPedidoRepository.save(item)       pedido.setValorTotal(calcularValorTotalPedido(pedido.getItens()));
    //    para cada item                           return pedidoRepository.save(pedido);   // 1 gravação, atômica
pedido.setValorTotal(valorTotal);
return pedidoRepository.save(pedido);
```

**Exclusão de conta.** Sem chaves estrangeiras, a cascata é feita no service, numa transação:

```java
@Transactional   // exige replica set + MongoTransactionManager
public void excluirConta() {
    pedidoRepository.deleteAllByUsuarioId(usuarioId);    // itens saem junto
    clienteRepository.deleteAllByUsuarioId(usuarioId);   // endereços saem junto
    produtoRepository.deleteAllByUsuarioId(usuarioId);
    usuarioRepository.deleteById(usuarioId);
}
```

**Bloqueio de exclusão.** Excluir um cliente ou produto que está em algum pedido continua bloqueado (HTTP 409). Antes a FK também garantia isso; agora só a verificação do service garante.

### 4.5 Dashboard: de Java para agregações

| Card | Fase 1 | Fase 2 |
| --- | --- | --- |
| Resumo | Carrega os pedidos e soma/conta em Java | `$match` → `$group` (`$sum`, `$addToSet`) |
| Evolução | Agrupa por dia/mês num `TreeMap` | `$group` por `$dateToString` |
| Últimos pedidos | Ordena a lista em Java e busca os clientes | `$sort` → `$limit 10` → `$lookup` em `clientes` |
| Top produtos | **1 consulta de itens por pedido (N+1)** e soma em Java | `$unwind` itens → `$group` por produto → `$sort` → `$limit 3` |

```js
// Top produtos (DashboardRepository.produtosMaisVendidos)
db.pedidos.aggregate([
  { $match: { usuarioId: ..., data: { $gte: ..., $lte: ... } } },   // usa o índice { usuarioId, data }
  { $unwind: "$itens" },                                            // um documento por item
  { $group: { _id: "$itens.produtoId", quantidade: { $sum: "$itens.quantidade" } } },
  { $sort: { quantidade: -1 } },
  { $limit: 3 },
  { $lookup: { from: "produtos", localField: "_id", foreignField: "_id", as: "produto" } }
])
```

As agregações ficam no novo `DashboardRepository`, e o `DashboardService` só monta as respostas (de 201 para 143 linhas). Os resultados foram comparados com a versão antiga, sobre os mesmos dados: os valores são idênticos.

---

## 5. Mudanças na API

As **URLs, os métodos HTTP e os nomes dos campos não mudaram**. A única mudança de contrato é o **tipo dos identificadores**:

```jsonc
// GET /pedidos/1 (Fase 1)                 // GET /pedidos/6b109f6ac18ea5fea1455536 (Fase 2)
{                                          {
  "id": 1,                                   "id": "6b109f6ac18ea5fea1455536",
  "data": "2026-06-05",                      "data": "2026-06-05",
  "valorTotal": 450.00,                      "valorTotal": 450.00,
  "clienteId": 3,                            "clienteId": "6b109f6ac18ea5fea1455527",
  "nomeCliente": "CH COMERCIO ...",          "nomeCliente": "CH COMERCIO ...",
  "itens": [                                 "itens": [
    { "produtoId": 18, ... }                   { "produtoId": "6b109f6ac18ea5fea1455533", ... }
  ]                                          ]
}                                          }
```

- **Path e filtros:** `@PathVariable Integer id` virou `String id` em todos os controllers, assim como o filtro `clienteId` do dashboard.
- **Corpo das requisições:** `clienteId` e `produtoId` passaram a ser `String` (`CriarPedidoRequest`, `ItemPedidoRequest`).
- **Endereço:** a resposta do cliente não tem mais `endereco.id`, porque o endereço não é mais uma entidade.
- **Nome do cliente no pedido:** é buscado com **uma** consulta para a lista inteira (`$in`), em vez de um carregamento por pedido.

---

## 6. Mudanças no frontend

- **Tipos dos ids:** `id`, `clienteId` e `produtoId` passaram de `number` para `string` nos models e services.
- **Id da rota:** as páginas de detalhe e edição deixaram de converter o id da URL com `Number(...)`. Com ObjectId, isso gerava `NaN`.
- **Número do pedido:** o pipe `codigoPedido` mostra um código curto do pedido (`#060B1B`, os 6 últimos caracteres do ObjectId) em vez do número sequencial da Fase 1 (`#1`).

---

## 7. Infraestrutura e dados

| | Fase 1 | Fase 2 |
| --- | --- | --- |
| Subir o banco | Instalar o PostgreSQL | `docker compose up -d` |
| Criar a estrutura | Hibernate (`ddl-auto`) ou o dump | Coleções criadas na 1ª gravação; índices criados pelo Spring na inicialização |
| Carregar os dados | `psql -f dump_gestao_pedidos.sql` | **A:** automático no 1º `docker compose up` (`/docker-entrypoint-initdb.d`). **B:** `mongorestore --archive=dump/gestao_pedidos.archive --drop` |
| Conversão dos dados | | `dump/seed_gestao_pedidos.js`: as linhas do dump SQL viram documentos (ids → ObjectId, endereço e itens embutidos) |

**Replica set.** O MongoDB roda como replica set de um nó, porque o MongoDB só tem transações em replica set. A imagem oficial não inicia o replica set durante a carga inicial, então o script `docker/mongo-init/01-iniciar-replica-set.js` faz isso antes do seed.

---

## 8. Vantagens e cuidados

**Ganhos**

- **Menos consultas:** um pedido completo é lido e gravado numa única operação, sem `JOIN`.
- **Atomicidade sem transação:** criar, editar ou excluir um pedido mexe num documento só.
- **Dashboard no banco:** o banco agrega e devolve só o resultado, e o N+1 do top produtos acabou.
- **Índices compostos:** criados de acordo com as consultas (verificável com `explain()`: `IXSCAN`).
- **Ambiente reproduzível:** um comando sobe o banco já com os dados (Docker).

**Cuidados (trade-offs)**

- **Integridade:** as verificações e a cascata que o banco fazia agora estão no código. Um erro no service pode deixar referências órfãs.
- **Desnormalização:** `nomeProduto` é copiado no item. É desejável para o histórico, mas o nome não acompanha a renomeação do produto.
- **Transações:** exigem replica set, o que deixa a infraestrutura mais complexa que a do PostgreSQL.
- **Ids:** ObjectId não é legível para o usuário. A numeração `#1, #2...` exigiria um contador próprio.
- **Tipos:** é preciso configurar o mapeamento (`Decimal128`, datas em UTC). Os padrões do Spring Data não servem para valores monetários.

---

## 9. Roteiro do vídeo (até 12 minutos)

### Preparação (antes de gravar)

- [ ] Banco com os dados da apresentação: `docker compose down -v` e `docker compose up -d`.
- [ ] Backend e frontend rodando; login feito com `teste@gmail.com` / `Teste123`.
- [ ] MongoDB Compass aberto em `mongodb://localhost:27017/?directConnection=true`, no banco `gestao_pedidos`.
- [ ] IDE com abas abertas: `Pedido.java`, `PedidoRepository.java`, `PedidoService.java`, `DashboardRepository.java`, `MongoConfig.java`.
- [ ] Este documento aberto, para mostrar as tabelas de comparação.
- [ ] Filtro do dashboard preparado: 01/06/2026 a 30/09/2026.

### Roteiro

| Tempo | Bloco | O que mostrar | O que falar |
| --- | --- | --- | --- |
| 0:00 – 0:45 | **Abertura** | README (tabela de tecnologias) | Objetivo da Fase 2: trocar o PostgreSQL pelo MongoDB mantendo a aplicação igual para o usuário. Por que o MongoDB: o domínio (pedido com itens) é um agregado de documentos |
| 0:45 – 2:30 | **Modelagem** | Seção 3 deste documento; Compass com um pedido aberto | 6 tabelas → 4 coleções. Endereço e itens embutidos, cliente e produto referenciados. Mostrar o documento do pedido com o array `itens` e comparar com as duas tabelas da Fase 1 |
| 2:30 – 3:30 | **Subindo o banco** | Terminal: `docker compose up -d` e `docker compose ps`; `docker-compose.yml` | Replica set (por causa das transações) e as duas formas de carregar os dados: automática pelo Docker ou importando o dump com `mongorestore` |
| 3:30 – 6:30 | **Aplicação funcionando** | Navegador | Login → dashboard (R$ 3.430,00, gráfico, top produtos) → criar um pedido com 2 itens → mostrar o **novo documento no Compass** → editar o pedido → tentar excluir um produto usado em pedido (bloqueado) → excluir o pedido |
| 6:30 – 7:30 | **Configuração e entidades** | `pom.xml`, `application.yaml`, `MongoConfig.java`, `Pedido.java` | Troca de dependência; `@Entity` → `@Document`; `@ManyToOne` → `clienteId` (ObjectId); lista de itens embutida; `Decimal128` (problema do valor gravado como texto) |
| 7:30 – 8:30 | **Repositórios e services** | `PedidoRepository.java`, `PedidoCriteria.java`, `PedidoService.salvar` e `UsuarioService.excluirConta` | `JpaRepository` → `MongoRepository`; `Specification` → `Criteria`; pedido gravado em uma operação; cascata manual com transação |
| 8:30 – 10:00 | **Dashboard com agregações** | `DashboardRepository.java` (pipeline do top produtos); opcional: rodar o pipeline no `mongosh` ou no Compass (aba *Aggregations*) | Antes: cálculo em Java com consultas N+1. Agora: `$match`/`$unwind`/`$group`/`$lookup` no banco, usando o índice `{usuarioId, data}`. Resultados conferidos com a versão antiga |
| 10:00 – 11:00 | **API e frontend** | Seção 5 (JSON antes/depois); DevTools → aba *Network* com a resposta de `/pedidos`; `pedido.model.ts` | Mesmas URLs; ids `Integer` → `String`; no front, `number` → `string`, fim do `Number(id)`, código curto do pedido |
| 11:00 – 12:00 | **Conclusão** | Seção 8 deste documento | Ganhos (menos consultas, atomicidade por documento, agregações) e cuidados (integridade na aplicação, replica set, desnormalização) |

### Dicas

- **Prioridade:** se o tempo apertar, encurte o bloco "API e frontend" (só a tabela de JSON) e mantenha "Aplicação funcionando" e "Dashboard com agregações", que são as partes mais demonstrativas.
- **Compass:** mostrar no Compass o documento criado pela tela é o momento mais claro do vídeo, porque ali se vê o pedido inteiro, com os itens, num único documento.
- **Índice:** para mostrar o índice em ação, rode `db.pedidos.find({ usuarioId: ObjectId("...") }).explain()` no `mongosh` e aponte o `IXSCAN`.
