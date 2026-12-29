-- 单据头保留原编号、状态、经办人和追溯链。领域表保存业务事实，不重新分配历史单号。
-- 同名客户按原销售账号隔离；只有同一账号、完全相同的客户名才归入同一份档案。
CREATE TABLE crm_customer (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_owner VARCHAR(40) NOT NULL,
    customer_name VARCHAR(120) NOT NULL,
    UNIQUE (account_owner, customer_name)
);
INSERT INTO definition_lock(scope_name) VALUES ('crm_customer');

CREATE TABLE crm_opportunity (
    document_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
    customer_id BIGINT NOT NULL REFERENCES crm_customer(id),
    product_name VARCHAR(600) NOT NULL,
    units INTEGER NOT NULL CHECK (units > 0),
    quoted_amount NUMERIC(15,2) NOT NULL CHECK (quoted_amount > 0)
);
CREATE INDEX opportunity_customer ON crm_opportunity(customer_id);

CREATE TABLE crm_follow_up (
    document_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
    opportunity_id BIGINT NOT NULL REFERENCES crm_opportunity(document_id) ON DELETE CASCADE,
    content VARCHAR(600) NOT NULL
);
CREATE INDEX follow_up_opportunity ON crm_follow_up(opportunity_id);

-- 早期直接导入的订单可能没有商机。合同独立保存签订时信息，不随客户档案变化。
CREATE TABLE sales_order (
    document_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
    opportunity_id BIGINT UNIQUE REFERENCES crm_opportunity(document_id) ON DELETE CASCADE,
    customer_id BIGINT NOT NULL REFERENCES crm_customer(id),
    contract_name VARCHAR(120) NOT NULL,
    product_name VARCHAR(600) NOT NULL,
    units INTEGER NOT NULL CHECK (units > 0),
    contract_amount NUMERIC(15,2) NOT NULL CHECK (contract_amount >= 0)
);
CREATE INDEX sales_customer ON sales_order(customer_id);

CREATE TABLE mes_work_order (
    document_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
    order_id BIGINT NOT NULL REFERENCES sales_order(document_id) ON DELETE CASCADE,
    product_name VARCHAR(120) NOT NULL,
    planned_units INTEGER NOT NULL CHECK (planned_units > 0)
);
CREATE INDEX work_order_sales ON mes_work_order(order_id);

INSERT INTO crm_customer(account_owner, customer_name)
SELECT owner, title FROM document WHERE kind='lead'
UNION
SELECT o.owner, o.title FROM document o WHERE o.kind='order' AND o.parent_id IS NULL;

INSERT INTO crm_opportunity(document_id, customer_id, product_name, units, quoted_amount)
SELECT d.id, c.id, d.detail, d.qty, d.amount FROM document d
JOIN crm_customer c ON c.account_owner=d.owner AND c.customer_name=d.title WHERE d.kind='lead';

INSERT INTO crm_follow_up(document_id, opportunity_id, content)
SELECT id, parent_id, detail FROM document WHERE kind='contact';

INSERT INTO sales_order(document_id, opportunity_id, customer_id, contract_name, product_name, units, contract_amount)
SELECT d.id, d.parent_id, COALESCE(p.customer_id,c.id), d.title, d.detail, d.qty, d.amount
FROM document d LEFT JOIN crm_opportunity p ON p.document_id=d.parent_id
LEFT JOIN crm_customer c ON c.account_owner=d.owner AND c.customer_name=d.title WHERE d.kind='order';

INSERT INTO mes_work_order(document_id, order_id, product_name, planned_units)
SELECT id, parent_id, title, qty FROM document WHERE kind='work';

-- 兼容原有工作台和报表。已拆分的字段以领域表为准，历史 document 原值仅保留作核对。
CREATE VIEW document_read AS
SELECT d.id, d.kind,
       CASE d.kind WHEN 'lead' THEN c.customer_name WHEN 'contact' THEN c.customer_name
                   WHEN 'order' THEN s.contract_name WHEN 'work' THEN w.product_name ELSE d.title END AS title,
       CASE d.kind WHEN 'lead' THEN p.product_name WHEN 'contact' THEN f.content
                   WHEN 'order' THEN s.product_name ELSE d.detail END AS detail,
       CASE d.kind WHEN 'lead' THEN p.units WHEN 'order' THEN s.units
                   WHEN 'work' THEN w.planned_units ELSE d.qty END AS qty,
       CASE d.kind WHEN 'lead' THEN p.quoted_amount WHEN 'order' THEN s.contract_amount ELSE d.amount END AS amount,
       d.status, d.parent_id, d.owner, d.created_at
FROM document d
LEFT JOIN crm_follow_up f ON f.document_id=d.id
LEFT JOIN crm_opportunity p ON p.document_id=COALESCE(f.opportunity_id,d.id)
LEFT JOIN crm_customer c ON c.id=p.customer_id
LEFT JOIN sales_order s ON s.document_id=d.id
LEFT JOIN mes_work_order w ON w.document_id=d.id;
