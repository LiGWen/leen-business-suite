select d.title from document d join material_purchase p on d.id=p.component_id
where p.purchase_id=?
