select coalesce(sum(qty),0) from document_read where parent_id=? and kind=?
