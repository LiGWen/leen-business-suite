select * from document_read where ? or (
    kind not in ('employee','purchase','expense','lead','receipt','payment','ticket','transfer','contact','processing')
    and (kind <> 'article' or status='已发布'))
    or (owner=? and (kind in ('expense','ticket')
        or (?='sales' and kind in ('lead','contact'))
        or (?='office' and kind in ('employee','transfer','purchase','payment'))))
    or (kind='ticket' and ?='sales')
    or (?='office' and kind='payment' and parent_id in
        (select id from document where kind='purchase' and owner=?))
order by id desc
