select coalesce(sum(amount),0) from document where parent_id=? and kind=?
