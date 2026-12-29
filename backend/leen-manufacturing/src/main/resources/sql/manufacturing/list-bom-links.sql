select p.id,p.title,l.title,l.qty,b.revision_id from document p
join document l on l.parent_id=p.id and l.kind in ('component','assembly')
left join bom_link b on b.assembly_id=l.id where p.kind='product' order by l.id
