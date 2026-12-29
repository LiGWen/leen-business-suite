insert into document(kind,title,detail,qty,amount,status,parent_id,owner) values
  ('order','客户','箱体',2,100,'已排产',null,'sales'),
  ('purchase','供应商','A',5,80,'已到货',null,'office'),
  ('raw','A','收料',5,0,'已收料',2,'office'),
  ('work','箱体','生产',2,0,'生产中',1,'factory'),
  ('allocation','A','领料',2,0,'已领用',4,'factory')
